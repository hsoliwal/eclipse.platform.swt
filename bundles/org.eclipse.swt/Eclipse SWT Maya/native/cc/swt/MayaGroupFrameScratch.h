/*******************************************************************************
 * Copyright (c) 2026 Synexia and contributors.
 * SPDX-License-Identifier: Apache-2.0 OR EPL-2.0
 *******************************************************************************/
#ifndef SWT_MAYA_GROUP_FRAME_SCRATCH_H
#define SWT_MAYA_GROUP_FRAME_SCRATCH_H

#include "MayaGroupTreePlan.h"
#include <cstddef>
#include <cstdint>
#include <new>
#include <stdexcept>
#include <type_traits>
#include <vector>

namespace swt_maya {

/**
 * Original-owner scratch for one copied-in JNI group frame. Long/Int/Float
 * bind to the platform's actual jlong/jint/jfloat: JNI can write directly
 * through Get*ArrayRegion and no Java array is pinned over COM work.
 *
 * UI-thread owned by one Composition; never shared with another Display.
 * Reuses vector capacities on subsequent smaller/equal frames. No native
 * image, COM or Java objects are retained here, only primitive frame values.
 */
template<class Long, class Int, class Float>
struct GroupFrameScratch final {
    static_assert(std::is_integral_v<Long> && sizeof(Long) == 8,
            "native group ids must have the exact JNI jlong representation");
    static_assert(std::is_integral_v<Int> && sizeof(Int) == 4,
            "native group parents/flags must have the JNI jint representation");
    static_assert(std::is_floating_point_v<Float> && sizeof(Float) == 4,
            "native group properties must have the JNI jfloat representation");
    static constexpr std::size_t PROPS = 7;
    static constexpr std::uint32_t VALID_FLAGS = 0x303u;

    std::vector<Long> ids;
    std::vector<Int> parents;
    std::vector<Int> flags;
    std::vector<Float> properties;
    std::vector<GroupTreeNode> nodes;

    // Fail without touching the compositor or its committed frame. A partial
    // allocation failure leaves only scratch state to be overwritten on retry.
    bool prepare(std::size_t count) noexcept {
        if (count > GroupTreePlan::MAX_NODES) return false;
        try {
            ids.resize(count);
            parents.resize(count);
            flags.resize(count);
            properties.resize(count * PROPS);
            nodes.resize(count);
            return true;
        } catch (const std::bad_alloc &) {
            return false;
        } catch (const std::length_error &) {
            return false;
        }
    }

    // Trust nothing but the already checked array lengths and prepared size.
    // Geometry, group ancestry and image-owner checks remain in GroupTreePlan.
    bool decode() noexcept {
        const std::size_t count = nodes.size();
        if (ids.size() != count || parents.size() != count || flags.size() != count
                || properties.size() != count * PROPS) return false;
        for (std::size_t i = 0; i < count; ++i) {
            const std::uint32_t bits = static_cast<std::uint32_t>(flags[i]);
            if ((bits & ~VALID_FLAGS) != 0u) return false;
            GroupTreeNode &node = nodes[i];
            node.id = static_cast<std::uint64_t>(ids[i]);
            node.parent = static_cast<std::int32_t>(parents[i]);
            node.kind = static_cast<std::uint8_t>(bits & 3u);
            node.visible = static_cast<std::uint8_t>((bits & 0x100u) != 0u);
            node.clipped = static_cast<std::uint8_t>((bits & 0x200u) != 0u);
            const std::size_t at = i * PROPS;
            node.x = properties[at];
            node.y = properties[at + 1];
            node.opacity = properties[at + 2];
            node.clipLeft = properties[at + 3];
            node.clipTop = properties[at + 4];
            node.clipRight = properties[at + 5];
            node.clipBottom = properties[at + 6];
        }
        return true;
    }
};

} // namespace swt_maya
#endif // SWT_MAYA_GROUP_FRAME_SCRATCH_H
