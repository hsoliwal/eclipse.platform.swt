/*******************************************************************************
 * Copyright (c) 2026 Synexia and contributors.
 * SPDX-License-Identifier: Apache-2.0 OR EPL-2.0
 *******************************************************************************/
#ifndef SWT_MAYA_GROUP_ID_RADIX_H
#define SWT_MAYA_GROUP_ID_RADIX_H

#include <algorithm>
#include <array>
#include <cstddef>
#include <cstdint>
#include <vector>

namespace swt_maya {

/**
 * Exact unsigned-64 identity ordering and duplicate refusal for one staged
 * Maya group frame. Source IDs are copied from the input before this call;
 * this atom never touches COM, JNI regions, or the committed scene.
 *
 * Already sorted/reverse-sorted frames return in linear time without scratch.
 * Small unsorted frames retain the standard library's tuned sort. Larger frames
 * use up to eight stable byte-counting passes over reusable primitive arrays,
 * skipping uniform-byte lanes and copying back after an odd pass count.
 * The caller owns both vectors, so the scratch survives between frames.
 * The only possible allocation is scratch growth to a new high-water count.
 */
inline bool sortAndCheckUniqueGroupIds(std::vector<std::uint64_t> &ids,
        std::vector<std::uint64_t> &scratch) {
    constexpr std::size_t SMALL_FRAME = 8192;
    const std::size_t count = ids.size();
    // Retained scene IDs commonly arrive in token order. A structural
    // frame still needs duplicate checking, but fully ordered vectors do
    // not need a comparison sort or any of the eight radix passes.
    bool increasing = true, decreasing = true;
    for (std::size_t i = 1; i < count; ++i) {
        if (ids[i - 1] > ids[i]) increasing = false;
        if (ids[i - 1] < ids[i]) decreasing = false;
        if (!increasing && !decreasing) break;
    }
    if (increasing) return std::adjacent_find(ids.begin(), ids.end()) == ids.end();
    if (decreasing) {
        std::reverse(ids.begin(), ids.end());
        return std::adjacent_find(ids.begin(), ids.end()) == ids.end();
    }
    if (count > SMALL_FRAME) {
        // reserve(count) before resize(count) avoids geometric overgrowth
        // from the previous high-water lane. The supported standard libraries
        // admit exact requested capacity, bounding 65,536 IDs to 512 KiB.
        if (scratch.capacity() < count) scratch.reserve(count);
        scratch.resize(count);
        std::uint64_t *read = ids.data();
        std::uint64_t *write = scratch.data();
        for (unsigned shift = 0; shift < 64; shift += 8) {
            std::array<std::size_t, 256> offsets{};
            for (std::size_t i = 0; i < count; ++i)
                ++offsets[static_cast<std::size_t>((read[i] >> shift) & 0xFFu)];
            // A byte lane identical for every element cannot alter order.
            // Skip it, rather than spending O(N) copying unchanged data.
            std::size_t occupied = 0;
            for (const std::size_t frequency : offsets)
                occupied += static_cast<std::size_t>(frequency != 0);
            if (occupied == 1) continue;
            std::size_t prefix = 0;
            for (std::size_t &bucket : offsets) {
                const std::size_t frequency = bucket;
                bucket = prefix;
                prefix += frequency;
            }
            for (std::size_t i = 0; i < count; ++i) {
                const std::uint64_t value = read[i];
                write[offsets[static_cast<std::size_t>((value >> shift) & 0xFFu)]++] = value;
            }
            std::swap(read, write);
        }
        // Uniform high-order bytes may leave an odd number of passes;
        // return the exact sorted prefix to the caller's original array.
        if (read != ids.data()) std::copy(read, read + count, ids.data());
    } else {
        std::sort(ids.begin(), ids.end());
    }
    return std::adjacent_find(ids.begin(), ids.end()) == ids.end();
}

} // namespace swt_maya
#endif // SWT_MAYA_GROUP_ID_RADIX_H
