/*******************************************************************************
 * Copyright (c) 2026 Synexia and contributors.
 * SPDX-License-Identifier: Apache-2.0 OR EPL-2.0
 *******************************************************************************/
#include "../MayaGroupTreePlan.h"
#include <algorithm>
#include <array>
#include <cassert>
#include <cmath>
#include <cstdint>
#include <iostream>
#include <limits>
#include <vector>

using swt_maya::GroupTreeNode;
using swt_maya::GroupTreePlan;
using Decision = GroupTreePlan::Decision;

namespace {
GroupTreeNode group(std::uint64_t id, int parent = -1, float opacity = 1.0f) {
    GroupTreeNode n;
    n.id = id; n.parent = parent; n.opacity = opacity;
    return n;
}
GroupTreeNode image(std::uint64_t id, int parent) {
    auto n = group(id, parent);
    n.kind = GroupTreeNode::Image;
    return n;
}
bool admits(std::uint64_t token) noexcept { return token >= 100 && token < 100000; }
void requireRejected(GroupTreePlan &planner, const std::vector<GroupTreeNode> &value) {
    assert(planner.stage(value.data(), value.size(), admits) == Decision::Rejected);
    assert(!planner.stagedValid());
}
void contracts() {
    GroupTreePlan plan;
    std::vector<GroupTreeNode> nodes{group(1), group(2, 0), image(100, 1), image(101, 0)};
    assert(plan.stage(nodes.data(), nodes.size(), admits) == Decision::Rebuild);
    assert(plan.stagedValid() && plan.accept());
    assert(plan.stage(nodes.data(), nodes.size(), admits) == Decision::Unchanged);
    for (std::size_t i = 0; i < nodes.size(); ++i) assert(plan.propertyDelta(i) == 0);
    assert(plan.accept());
    assert(plan.propertyDelta(1) == 0 && !plan.stagedValid());
    nodes[1].opacity = 0.5f;
    assert(plan.stage(nodes.data(), nodes.size(), admits) == Decision::Properties);
    assert(plan.propertyDelta(1) == GroupTreePlan::PROP_OPACITY);
    assert(plan.propertyDelta(0) == 0 && plan.propertyDelta(2) == 0);
    assert(plan.accept());
    nodes[1].x = 25.0f;
    nodes[1].y = -10.0f; // motion is a property delta, never a topology rebuild
    assert(plan.stage(nodes.data(), nodes.size(), admits) == Decision::Properties);
    assert(plan.propertyDelta(1) == (GroupTreePlan::PROP_X | GroupTreePlan::PROP_Y));
    assert(plan.accept());
    nodes[1].clipped = 1;
    nodes[1].clipRight = 50.0f; nodes[1].clipBottom = 40.0f;
    assert(plan.stage(nodes.data(), nodes.size(), admits) == Decision::Properties);
    assert(plan.propertyDelta(1) == GroupTreePlan::PROP_CLIP);
    assert(plan.accept());
    nodes[2].parent = 0;
    assert(plan.stage(nodes.data(), nodes.size(), admits) == Decision::Rebuild);
    assert(plan.propertyDelta(2) == 0); // topology uses the full replay lane
    assert(plan.accept());
    std::swap(nodes[2], nodes[3]);
    assert(plan.stage(nodes.data(), nodes.size(), admits) == Decision::Rebuild);
    assert(plan.accept());
    nodes[3].visible = 0;
    assert(plan.stage(nodes.data(), nodes.size(), admits) == Decision::Rebuild);
    assert(plan.accept());
    auto broken = nodes;
    broken[2].id = broken[1].id; requireRejected(plan, broken);
    broken = nodes; broken[2].parent = 2; requireRejected(plan, broken);
    broken = nodes; broken[2].parent = 3; requireRejected(plan, broken);
    broken = nodes; broken[3].parent = 2; requireRejected(plan, broken);
    broken = nodes; broken[1].parent = 1; requireRejected(plan, broken);
    broken = nodes; broken[0].parent = -2; requireRejected(plan, broken);
    broken = nodes; broken[0].id = 0; requireRejected(plan, broken);
    broken = nodes; broken[1].visible = 2; requireRejected(plan, broken);
    broken = nodes; broken[1].clipped = 2; requireRejected(plan, broken);
    broken = nodes; broken[1].kind = 3; requireRejected(plan, broken);
    broken = nodes; broken[0].opacity = std::numeric_limits<float>::quiet_NaN(); requireRejected(plan, broken);
    broken = nodes; broken[0].opacity = -1.0f; requireRejected(plan, broken);
    broken = nodes; broken[0].opacity = 2.0f; requireRejected(plan, broken);
    broken = nodes; broken[0].x = std::numeric_limits<float>::quiet_NaN(); requireRejected(plan, broken);
    broken = nodes; broken[0].y = std::numeric_limits<float>::infinity(); requireRejected(plan, broken);
    broken = nodes; broken[0].clipped = 1; broken[0].clipRight = -1.0f; requireRejected(plan, broken);
    broken = nodes; broken[0].clipped = 1; broken[0].clipRight = std::numeric_limits<float>::infinity(); requireRejected(plan, broken);
    broken = nodes; broken[2].id = 900000; requireRejected(plan, broken);
    assert(plan.propertyDelta(1) == 0); // a rejected frame is not visible
    assert(plan.committedValid() && plan.committed().size() == nodes.size());
    assert(plan.stage(nodes.data(), nodes.size(), admits) == Decision::Unchanged);
    plan.invalidate();
    assert(plan.stage(nodes.data(), nodes.size(), admits) == Decision::Rebuild);
    assert(plan.accept());
    assert(!plan.accept());
    std::vector<GroupTreeNode> deep;
    for (int i = 0; i < 33; ++i) deep.push_back(group(i + 1, i - 1));
    requireRejected(plan, deep);
    assert(plan.stage(nullptr, 1, admits) == Decision::Rejected);
    assert(plan.stage(nullptr, GroupTreePlan::MAX_NODES + 1, admits) == Decision::Rejected);
    assert(plan.stage(nullptr, 0, admits) == Decision::Rebuild);
    assert(plan.accept());
}

void differential() {
    GroupTreePlan planner;
    std::vector<GroupTreeNode> accepted;
    bool valid = false;
    std::uint32_t seed = 0xC0FFEE77u;
    auto next = [&seed]() noexcept {
        seed ^= seed << 13;
        seed ^= seed >> 17;
        seed ^= seed << 5;
        return seed;
    };
    std::uint64_t noops = 0, properties = 0, rebuilds = 0, retries = 0;
    for (int step = 0; step < 120000; ++step) {
        std::vector<GroupTreeNode> desired{group(1), group(2, 0), group(3, 1), group(4)};
        for (int i = 0; i < 24; ++i) {
            int parent = static_cast<int>(next() % 4);
            GroupTreeNode leaf = image(static_cast<std::uint64_t>(100 + i), parent);
            leaf.visible = static_cast<std::uint8_t>((next() & 3u) != 0u);
            desired.push_back(leaf);
        }
        for (int i = static_cast<int>(desired.size()) - 1; i > 4; --i) {
            const int j = 4 + static_cast<int>(next() % static_cast<std::uint32_t>(i - 3));
            std::swap(desired[static_cast<std::size_t>(i)], desired[static_cast<std::size_t>(j)]);
        }
        desired[1].opacity = static_cast<float>(next() % 101) / 100.0f;
        desired[1].x = static_cast<float>(next() % 200) - 100.0f;
        desired[1].y = static_cast<float>(next() % 200) - 100.0f;
        desired[2].clipped = 1;
        desired[2].clipRight = 64.0f;
        desired[2].clipBottom = static_cast<float>(1 + next() % 128);
        if (step % 11 == 0 && valid) desired = accepted;
        if (step % 101 == 0 && !desired.empty()) desired[0].opacity = static_cast<float>(step % 100) / 100.0f;
        if (step % 311 == 0) {
            planner.invalidate();
            valid = false;
        }
        Decision expected = valid && desired.size() == accepted.size()
                ? Decision::Unchanged : Decision::Rebuild;
        if (expected == Decision::Unchanged) {
            for (std::size_t i = 0; i < desired.size(); ++i) {
                const auto &x = desired[i], &y = accepted[i];
                if (x.id != y.id || x.parent != y.parent || x.kind != y.kind
                        || x.visible != y.visible) { expected = Decision::Rebuild; break; }
                if (x.opacity != y.opacity || x.x != y.x || x.y != y.y || x.clipped != y.clipped
                        || (x.clipped && (x.clipLeft != y.clipLeft || x.clipTop != y.clipTop
                                || x.clipRight != y.clipRight || x.clipBottom != y.clipBottom)))
                    expected = Decision::Properties;
            }
        }
        const Decision actual = planner.stage(desired.data(), desired.size(), admits);
        assert(actual == expected);
        if (actual == Decision::Unchanged || actual == Decision::Properties) {
            // Independently compare all axes, even if a preceding node moved.
            for (std::size_t i = 0; i < desired.size(); ++i) {
                const auto &x = desired[i], &y = accepted[i];
                std::uint8_t expectedBits = 0;
                if (x.x != y.x) expectedBits |= GroupTreePlan::PROP_X;
                if (x.y != y.y) expectedBits |= GroupTreePlan::PROP_Y;
                if (x.opacity != y.opacity) expectedBits |= GroupTreePlan::PROP_OPACITY;
                if (x.clipped != y.clipped || (x.clipped && (
                        x.clipLeft != y.clipLeft || x.clipTop != y.clipTop
                        || x.clipRight != y.clipRight || x.clipBottom != y.clipBottom)))
                    expectedBits |= GroupTreePlan::PROP_CLIP;
                assert(planner.propertyDelta(i) == expectedBits);
            }
        }
        switch (actual) {
            case Decision::Unchanged: ++noops; break;
            case Decision::Properties: ++properties; break;
            case Decision::Rebuild: ++rebuilds; break;
            default: assert(false);
        }
        if (step % 547 == 0) {
            planner.invalidate();
            valid = false;
            ++retries;
        } else {
            assert(planner.accept());
            accepted = desired;
            valid = true;
        }
    }
    assert(noops > 100 && properties > 0 && rebuilds > 0 && retries > 0);
    std::cout << "MayaGroupTreePlanTest PASS 120000 frames; noops " << noops
              << " properties " << properties << " rebuilds " << rebuilds
              << " recovery " << retries << "\n";
}
// At the native frame cap, one parent X move is ONE planned COM property
// setter, not a walk of four setters per descendant. These are operation
// counts, not a Windows GPU timing benchmark.
void setterBudgetProof() {
    constexpr std::array<std::size_t, 4> sizes{{100, 1000, 10000, 65536}};
    for (std::size_t count : sizes) {
        GroupTreePlan plan;
        std::vector<GroupTreeNode> nodes;
        nodes.reserve(count);
        nodes.push_back(group(1));
        for (std::size_t i = 1; i < count; ++i)
            nodes.push_back(image(100 + static_cast<std::uint64_t>(i), 0));
        assert(plan.stage(nodes.data(), nodes.size(), admits) == Decision::Rebuild);
        assert(plan.accept());
        nodes[0].x = 7.0f;
        assert(plan.stage(nodes.data(), nodes.size(), admits) == Decision::Properties);
        std::size_t setters = 0;
        for (std::size_t i = 0; i < count; ++i) {
            std::uint8_t bits = plan.propertyDelta(i);
            while (bits) {
                setters += bits & 1u;
                bits >>= 1;
            }
        }
        assert(setters == 1);
        assert(plan.propertyDelta(0) == GroupTreePlan::PROP_X);
        assert(plan.propertyDelta(count - 1) == 0);
        assert(plan.accept());
        assert(plan.stage(nodes.data(), nodes.size(), admits) == Decision::Unchanged);
        assert(plan.propertyDelta(0) == 0);
    }
    std::cout << "MayaGroupTreeSetterBudget PASS: 100,1000,10000,65536 nodes, "
              << "one changed X setter per scene\\n";
}
} // namespace
int main() { contracts(); differential(); setterBudgetProof(); }
