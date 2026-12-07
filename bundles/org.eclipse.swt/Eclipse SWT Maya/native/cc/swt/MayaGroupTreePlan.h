/*******************************************************************************
 * Copyright (c) 2026 Synexia and contributors.
 * SPDX-License-Identifier: Apache-2.0 OR EPL-2.0
 *******************************************************************************/
#ifndef SWT_MAYA_GROUP_TREE_PLAN_H
#define SWT_MAYA_GROUP_TREE_PLAN_H

#include <algorithm>
#include <array>
#include <cmath>
#include <cstddef>
#include <cstdint>
#include <limits>
#include <new>
#include <stdexcept>
#include <vector>
#include "MayaGroupIdRadix.h"

namespace swt_maya {

// Portable, original-owner native composition PRE-FLIGHT. All identities are
// stable nonzero logical tokens, not pointers. Parent is an index in the same
// bottom-to-top frame; -1 addresses the existing composition root. Native
// group nodes do not own bitmaps or SWT Controls. Leaf ownership must be
// checked by the caller before any DirectComposition mutation.
struct GroupTreeNode {
    enum : std::uint8_t { Group = 1, Image = 2 };
    std::uint64_t id = 0;
    std::int32_t parent = -1;
    std::uint8_t kind = Group;
    std::uint8_t visible = 1;
    std::uint8_t clipped = 0;
    float opacity = 1.0f;
    // Relative to the parent visual. Enables native ribbon and drawer motion.
    float x = 0.0f, y = 0.0f;
    float clipLeft = 0.0f, clipTop = 0.0f;
    float clipRight = 0.0f, clipBottom = 0.0f;
};

class GroupTreePlan final {
public:
    static constexpr std::size_t MAX_NODES = 65536;
    static constexpr std::int32_t MAX_DEPTH = 32;
    enum class Decision : std::uint8_t { Rejected, Unchanged, Properties, Rebuild };
    // A no-change fast path is safe only for an already committed native
    // group tree with no pending source upload. The caller must still run
    // device-health, group-ID and image-owner validation before this gate.
    static constexpr bool canFastNoop(Decision decision, bool groupMode,
            bool pendingSurfaceCommit) noexcept {
        return decision == Decision::Unchanged && groupMode && !pendingSurfaceCommit;
    }
    // Native COM setter mask: update only the changed primitive signals.
    enum : std::uint8_t { PROP_X = 1, PROP_Y = 2, PROP_OPACITY = 4, PROP_CLIP = 8,
        PROP_ALL = PROP_X | PROP_Y | PROP_OPACITY | PROP_CLIP };

private:
    std::vector<GroupTreeNode> committed_;
    std::vector<GroupTreeNode> requested_;
    std::vector<std::uint64_t> sortedIds_;
    std::vector<std::uint64_t> radixScratch_; // reusable duplicate-check high water
    std::vector<std::int32_t> depths_;
    bool committedValid_ = false;
    bool stagedValid_ = false;

    static bool sameStructure(const GroupTreeNode &a, const GroupTreeNode &b) noexcept {
        return a.id == b.id && a.parent == b.parent && a.kind == b.kind
                && a.visible == b.visible;
    }
    static bool sameProperties(const GroupTreeNode &a, const GroupTreeNode &b) noexcept {
        return a.opacity == b.opacity && a.x == b.x && a.y == b.y && a.clipped == b.clipped
                && (!a.clipped || (a.clipLeft == b.clipLeft && a.clipTop == b.clipTop
                        && a.clipRight == b.clipRight && a.clipBottom == b.clipBottom));
    }
    static bool finiteRange(float x) noexcept {
        return std::isfinite(x) && x >= -1048576.0f && x <= 1048576.0f;
    }

public:
    // The caller must provide a noexcept predicate for whether an image token
    // belongs to the current composition. No JNIEnv, COM object or widget is
    // inspected by this portable planner. No committed state changes here.
    template<class OwnsImage>
    Decision stage(const GroupTreeNode *nodes, std::size_t count, OwnsImage ownsImage) {
        stagedValid_ = false;
        requested_.clear();
        if (count > MAX_NODES || (count != 0 && nodes == nullptr)) return Decision::Rejected;
        try {
            // A null zero-length frame is valid; avoid null pointer arithmetic.
            if (count != 0) requested_.assign(nodes, nodes + count);
            depths_.clear();
            depths_.reserve(count);
            // A native group is one atomic sibling. Its descendants must form
            // a contiguous depth-first interval; parent-before-child alone
            // would permit an unrelated layer between two group children.
            // This fixed 32-entry stack adds no per-frame heap allocation.
            std::array<std::int32_t, MAX_DEPTH> openGroups{};
            std::int32_t open = 0;
            for (std::size_t i = 0; i < count; i++) {
                const GroupTreeNode &n = requested_[i];
                if (n.id == 0 || (n.kind != GroupTreeNode::Group && n.kind != GroupTreeNode::Image)
                        || n.visible > 1 || n.clipped > 1
                        || !std::isfinite(n.opacity) || n.opacity < 0.0f || n.opacity > 1.0f
                        || !finiteRange(n.x) || !finiteRange(n.y)
                        || (n.clipped && (!finiteRange(n.clipLeft) || !finiteRange(n.clipTop)
                                || !finiteRange(n.clipRight) || !finiteRange(n.clipBottom)
                                || n.clipRight < n.clipLeft || n.clipBottom < n.clipTop))) {
                    requested_.clear();
                    return Decision::Rejected;
                }
                std::int32_t depth = 1;
                std::int32_t parentDepth = 0;
                if (n.parent != -1) {
                    if (n.parent < 0 || static_cast<std::size_t>(n.parent) >= i
                            || requested_[static_cast<std::size_t>(n.parent)].kind != GroupTreeNode::Group) {
                        requested_.clear();
                        return Decision::Rejected;
                    }
                    parentDepth = depths_[static_cast<std::size_t>(n.parent)];
                    depth = parentDepth + 1;
                    if (depth > MAX_DEPTH) {
                        requested_.clear();
                        return Decision::Rejected;
                    }
                }
                // Once an ancestor's subtree closes, re-entering it would
                // violate CSS/SVG stacking-context atomicity. Checking the
                // immediate open parent also catches noncontiguous descendants
                // of an ancestor in a single O(1) check per node.
                if (parentDepth > open || (parentDepth != 0
                        && openGroups[static_cast<std::size_t>(parentDepth - 1)] != n.parent)) {
                    requested_.clear();
                    return Decision::Rejected;
                }
                open = parentDepth;
                if (n.kind == GroupTreeNode::Group)
                    openGroups[static_cast<std::size_t>(open++)] = static_cast<std::int32_t>(i);
                if (n.kind == GroupTreeNode::Image && !ownsImage(n.id)) {
                    requested_.clear();
                    return Decision::Rejected;
                }
                depths_.push_back(depth);
            }
            // After validating all current coordinates, ancestry, kind and
            // image ownership, a structurally identical committed frame
            // inherits its already-proven unique IDs. No sort is necessary
            // for unchanged/property-only frames, even at MAX_NODES.
            if (committedValid_ && requested_.size() == committed_.size()) {
                bool sameTopology = true;
                bool propertiesChanged = false;
                for (std::size_t i = 0; i < count; ++i) {
                    if (!sameStructure(requested_[i], committed_[i])) {
                        sameTopology = false;
                        break;
                    }
                    propertiesChanged |= !sameProperties(requested_[i], committed_[i]);
                }
                if (sameTopology) {
                    stagedValid_ = true;
                    return propertiesChanged ? Decision::Properties : Decision::Unchanged;
                }
            }
            // A structural change must independently prove uniqueness.
            // Retain std::sort for small sets; use 8-pass unsigned radix
            // ordering and a reusable primitive lane only for large sets.
            sortedIds_.clear();
            sortedIds_.reserve(count);
            for (const GroupTreeNode &node : requested_) sortedIds_.push_back(node.id);
            if (!sortAndCheckUniqueGroupIds(sortedIds_, radixScratch_)) {
                requested_.clear();
                return Decision::Rejected;
            }
            stagedValid_ = true;
            return Decision::Rebuild;
        } catch (const std::bad_alloc &) {
            requested_.clear();
            return Decision::Rejected;
        } catch (const std::length_error &) {
            requested_.clear();
            return Decision::Rejected;
        }
    }

    // No native side effects. Accept only after an actual successful OS Commit.
    bool accept() noexcept {
        if (!stagedValid_) return false;
        committed_.swap(requested_);
        requested_.clear();
        stagedValid_ = false;
        committedValid_ = true;
        return true;
    }
    void invalidate() noexcept { committedValid_ = false; stagedValid_ = false; }
    bool committedValid() const noexcept { return committedValid_; }
    bool stagedValid() const noexcept { return stagedValid_; }
    // Use only for a validated Properties frame. Structural rebuilding uses
    // PROP_ALL. Invalid/stale indices and a rejected frame schedule no work.
    std::uint8_t propertyDelta(std::size_t at) const noexcept {
        if (!stagedValid_ || !committedValid_ || at >= requested_.size()
                || at >= committed_.size()) return 0;
        const auto &next = requested_[at], &old = committed_[at];
        if (!sameStructure(next, old)) return 0;
        std::uint8_t bits = 0;
        if (next.x != old.x) bits |= PROP_X;
        if (next.y != old.y) bits |= PROP_Y;
        if (next.opacity != old.opacity) bits |= PROP_OPACITY;
        if (next.clipped != old.clipped || (next.clipped && (
                next.clipLeft != old.clipLeft || next.clipTop != old.clipTop
                || next.clipRight != old.clipRight || next.clipBottom != old.clipBottom)))
            bits |= PROP_CLIP;
        return bits;
    }
    const std::vector<GroupTreeNode> &committed() const noexcept { return committed_; }
    const std::vector<GroupTreeNode> &requested() const noexcept { return requested_; }
};

} // namespace swt_maya
#endif // SWT_MAYA_GROUP_TREE_PLAN_H
