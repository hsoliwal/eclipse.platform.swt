/*******************************************************************************
 * Copyright (c) 2026 Synexia and contributors.
 * SPDX-License-Identifier: Apache-2.0 OR EPL-2.0
 *******************************************************************************/
#include "../MayaGroupIdRadix.h"
#include <algorithm>
#include <array>
#include <cassert>
#include <cstddef>
#include <cstdint>
#include <iostream>
#include <limits>
#include <vector>

namespace {
void oracle(const std::vector<std::uint64_t> &input,
            std::vector<std::uint64_t> &scratch) {
    auto expected = input;
    std::sort(expected.begin(), expected.end());
    const bool unique = std::adjacent_find(expected.begin(), expected.end()) == expected.end();
    auto actual = input;
    assert(swt_maya::sortAndCheckUniqueGroupIds(actual, scratch) == unique);
    assert(actual == expected);
}

void contractTests() {
    std::vector<std::uint64_t> scratch;
    oracle({}, scratch);
    oracle({0}, scratch);
    oracle({0, 0}, scratch);
    oracle({std::numeric_limits<std::uint64_t>::max(), 0, 1, (1ULL << 63)}, scratch);
    oracle({0, (1ULL << 32), (1ULL << 63), (1ULL << 32), 0}, scratch);
    // Full-size and threshold-adjacent monotone frames, with and without
    // duplicate IDs, must be sorted and classified without radix scratch.
    for (const std::size_t count : {8192u, 8193u, 16384u, 65536u}) {
        std::vector<std::uint64_t> ascending(count);
        for (std::size_t i = 0; i < count; ++i)
            ascending[i] = (1ULL << 63) | static_cast<std::uint64_t>(i);
        auto descending = ascending;
        std::reverse(descending.begin(), descending.end());
        oracle(ascending, scratch);
        oracle(descending, scratch);
        ascending.back() = ascending[ascending.size() - 2];
        descending.front() = descending[1];
        oracle(ascending, scratch);
        oracle(descending, scratch);
        std::vector<std::uint64_t> same(count, 0xFF12345600000122ULL);
        oracle(same, scratch);
    }
    // High bytes that are identical in all IDs produce an odd number
    // of effective radix passes: the final sorted copy must reach ids.
    for (unsigned bits : {8u, 16u, 24u, 32u, 40u, 48u, 56u}) {
        std::vector<std::uint64_t> values(16384);
        const std::uint64_t mask = (1ULL << bits) - 1;
        for (std::size_t i = 0; i < values.size(); ++i)
            values[i] = (0xD200000000000000ULL & ~mask) |
                    ((static_cast<std::uint64_t>(i) * 0x9E3779B97F4A7C15ULL) & mask);
        oracle(values, scratch);
        values.back() = values.front();
        oracle(values, scratch);
    }
    for (std::size_t count : {1u, 2u, 127u, 128u, 129u, 255u, 256u, 257u,
                              1024u, 65535u, 65536u}) {
        std::vector<std::uint64_t> values(count);
        for (std::size_t i = 0; i < count; ++i)
            values[i] = (static_cast<std::uint64_t>(count - i) << 40) |
                        static_cast<std::uint64_t>((i * 251u) & 65535u);
        oracle(values, scratch);
        if (count >= 2) {
            values.back() = values.front();
            oracle(values, scratch);
        }
    }
}

void differentialAndWarmReuse() {
    std::vector<std::uint64_t> scratch;
    std::uint64_t seed = 0xC001D00DF00DABCDULL;
    const auto next = [&seed]() noexcept {
        seed ^= seed << 13;
        seed ^= seed >> 7;
        seed ^= seed << 17;
        return seed;
    };
    // Heat the maximum admitted group to prove both small and large
    // randomized frames cause no further scratch reallocations.
    std::vector<std::uint64_t> warmed(65536);
    for (std::size_t i = 0; i < warmed.size(); ++i)
        warmed[i] = static_cast<std::uint64_t>(i) * 0x9E3779B97F4A7C15ULL;
    assert(swt_maya::sortAndCheckUniqueGroupIds(warmed, scratch));
    assert(scratch.capacity() >= warmed.size());
    const std::size_t capacity = scratch.capacity();
    std::uint64_t uniqueCases = 0, duplicateCases = 0;
    for (int frame = 0; frame < 20000; ++frame) {
        const std::size_t count = static_cast<std::size_t>(next() % 2049u);
        std::vector<std::uint64_t> ids(count);
        for (std::size_t i = 0; i < count; ++i) {
            const std::uint64_t randomId = next();
            ids[i] = ((frame & 3) == 0) ? randomId :
                ((frame & 3) == 1 ? randomId & 0xFFFFu :
                ((frame & 3) == 2 ? randomId & 0xFFu : randomId | (1ULL << 63)));
        }
        if (count > 1 && frame % 7 == 0) ids.back() = ids.front();
        auto sorted = ids;
        std::sort(sorted.begin(), sorted.end());
        const bool expected = std::adjacent_find(sorted.begin(), sorted.end()) == sorted.end();
        const bool actual = swt_maya::sortAndCheckUniqueGroupIds(ids, scratch);
        assert(actual == expected && ids == sorted);
        assert(scratch.capacity() == capacity);
        if (actual) ++uniqueCases;
        else ++duplicateCases;
    }
    // Exercise the linear eight-pass path repeatedly after warming capacity.
    // Include unique high-bit tokens, duplicate aliases and the precise
    // switch boundary (8192 is standard sort; 8193 is radix).
    for (int frame = 0; frame < 600; ++frame) {
        const std::size_t count = 8193u + next() % 8192u;
        std::vector<std::uint64_t> ids(count);
        for (std::size_t i = 0; i < count; ++i)
            ids[i] = (static_cast<std::uint64_t>(frame) << 48) | next();
        if (frame % 5 == 0) ids.back() = ids.front();
        auto sorted = ids;
        std::sort(sorted.begin(), sorted.end());
        const bool expected = std::adjacent_find(sorted.begin(), sorted.end()) == sorted.end();
        const bool actual = swt_maya::sortAndCheckUniqueGroupIds(ids, scratch);
        assert(actual == expected && ids == sorted);
        assert(scratch.capacity() == capacity);
        if (actual) ++uniqueCases;
        else ++duplicateCases;
    }
    assert(uniqueCases > 0 && duplicateCases > 0);
    std::cout << "MayaGroupIdRadixTest PASS 20600 differential frames; unique "
              << uniqueCases << ", duplicate " << duplicateCases
              << ", warm scratch capacity " << capacity << '\n';
}
// A gradually growing long-lived Composition can otherwise double scratch
// capacity on its last 65,536-ID resize, retaining ~1 MiB rather than the
// desired 512 KiB. Test a reproducible allocator-growth staircase.
void boundedScratchHighWater() {
    std::vector<std::uint64_t> scratch;
    for (std::size_t count : {8193u, 16000u, 32000u, 65535u, 65536u}) {
        std::vector<std::uint64_t> ids(count);
        for (std::size_t i = 0; i < count; ++i)
            ids[i] = static_cast<std::uint64_t>(i) * 0x9E3779B97F4A7C15ULL;
        assert(swt_maya::sortAndCheckUniqueGroupIds(ids, scratch));
        assert(std::is_sorted(ids.begin(), ids.end()));
        assert(scratch.capacity() <= 65536);
    }
    std::cout << "MayaGroupRadixScratchBound PASS 65536 IDs, capacity "
              << scratch.capacity() << "\n";
}
} // namespace
int main() { contractTests(); differentialAndWarmReuse(); boundedScratchHighWater(); }
