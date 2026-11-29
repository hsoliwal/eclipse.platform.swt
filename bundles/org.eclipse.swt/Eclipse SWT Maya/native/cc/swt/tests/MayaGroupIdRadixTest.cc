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
    std::vector<std::uint64_t> warmed(65536, 0);
    assert(!swt_maya::sortAndCheckUniqueGroupIds(warmed, scratch));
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
} // namespace
int main() { contractTests(); differentialAndWarmReuse(); }
