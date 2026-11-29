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
 * Small frames retain the standard library's tuned sort. Larger frames use
 * eight stable byte-counting passes over two reusable primitive arrays.
 * The caller owns both vectors, so the scratch survives between frames.
 * The only possible allocation is scratch growth to a new high-water count.
 */
inline bool sortAndCheckUniqueGroupIds(std::vector<std::uint64_t> &ids,
        std::vector<std::uint64_t> &scratch) {
    constexpr std::size_t SMALL_FRAME = 8192;
    const std::size_t count = ids.size();
    if (count > SMALL_FRAME) {
        scratch.resize(count);
        std::uint64_t *read = ids.data();
        std::uint64_t *write = scratch.data();
        for (unsigned shift = 0; shift < 64; shift += 8) {
            std::array<std::size_t, 256> offsets{};
            for (std::size_t i = 0; i < count; ++i)
                ++offsets[static_cast<std::size_t>((read[i] >> shift) & 0xFFu)];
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
        // Eight passes is even: the final ordered prefix resides in ids.
    } else {
        std::sort(ids.begin(), ids.end());
    }
    return std::adjacent_find(ids.begin(), ids.end()) == ids.end();
}

} // namespace swt_maya
#endif // SWT_MAYA_GROUP_ID_RADIX_H
