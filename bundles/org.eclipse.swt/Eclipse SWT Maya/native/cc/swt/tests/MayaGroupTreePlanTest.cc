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
    assert(plan.propertyDelta(2) == 0);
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
    assert(plan.propertyDelta(1) == 0); // a rejected input is not visible
    // Parent-before-child and unique IDs are insufficient for an atomic
    // stacking context: these children re-enter a completed group subtree.
    requireRejected(plan, {group(1), group(2, 0), image(100, 1),
            image(101, 0), image(102, 1)});
    requireRejected(plan, {group(1), image(100, 0), group(2), image(101, 0)});
    // A sibling group and a nested grandchild stay legal in true DFS order.
    assert(plan.stage(nodes.data(), nodes.size(), admits) == Decision::Unchanged);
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
        // Make legal DFS-preorder group subtrees while permuting each sibling
        // region independently. The old arbitrary cross-parent leaf shuffle
        // admitted a flat Z permutation that no atomic group tree can paint.
        std::vector<GroupTreeNode> desired{group(1), group(2, 0), group(3, 1)};
        auto appendLeaves = [&](int parent, int firstId) {
            std::array<GroupTreeNode, 6> siblings{};
            for (int i = 0; i < 6; ++i) {
                siblings[static_cast<std::size_t>(i)] = image(
                        static_cast<std::uint64_t>(firstId + i), parent);
                siblings[static_cast<std::size_t>(i)].visible =
                        static_cast<std::uint8_t>((next() & 3u) != 0u);
            }
            for (int i = 5; i > 0; --i) {
                const int j = static_cast<int>(next() % static_cast<std::uint32_t>(i + 1));
                std::swap(siblings[static_cast<std::size_t>(i)],
                        siblings[static_cast<std::size_t>(j)]);
            }
            desired.insert(desired.end(), siblings.begin(), siblings.end());
        };
        appendLeaves(2, 100); // grandchild group: indices 3..8
        appendLeaves(1, 106); // child group: indices 9..14
        appendLeaves(0, 112); // root's own children: 15..20
        desired.push_back(group(4)); // a separate root, index 21
        appendLeaves(21, 118);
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
        if (step % 97 == 0) {
            auto interrupted = desired;
            // Both parents precede both children, but swapping children at
            // indices 3 and 9 interleaves group 3 with its parent's own child.
            std::swap(interrupted[3], interrupted[9]);
            assert(planner.stage(interrupted.data(), interrupted.size(), admits)
                    == Decision::Rejected);
            assert(!planner.stagedValid());
            assert(planner.committedValid() == valid);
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
// An independent O(N^2) paint-order oracle: after a subtree is exited,
// no later node may be its descendant. This is intentionally not the
// production stack algorithm, so it catches off-by-one and stale-stack bugs.
bool referenceContiguous(const std::vector<GroupTreeNode> &nodes) {
    for (std::size_t parent = 0; parent < nodes.size(); ++parent) {
        if (nodes[parent].kind != GroupTreeNode::Group) continue;
        bool exited = false;
        for (std::size_t i = parent + 1; i < nodes.size(); ++i) {
            bool descendant = false;
            for (int current = nodes[i].parent; current != -1;
                    current = nodes[static_cast<std::size_t>(current)].parent) {
                if (current == static_cast<int>(parent)) { descendant = true; break; }
            }
            if (descendant && exited) return false;
            if (!descendant) exited = true;
        }
    }
    return true;
}
void independentOrderOracle() {
    GroupTreePlan planner;
    const auto owns = [](std::uint64_t id) noexcept { return id >= 100 && id <= 200; };
    std::uint32_t seed = 0x1729a531u;
    auto next = [&seed]() noexcept {
        seed ^= seed << 13;
        seed ^= seed >> 17;
        seed ^= seed << 5;
        return seed;
    };
    int accepted = 0, refused = 0;
    std::vector<GroupTreeNode> previous;
    for (int step = 0; step < 20000; ++step) {
        // Three nested groups; 18 image children in three consecutive bands.
        // All IDs and parents remain valid after swapping any two images.
        std::vector<GroupTreeNode> proposed{group(1), group(2, 0), group(3, 1)};
        for (int band = 0; band < 3; ++band)
            for (int j = 0; j < 6; ++j)
                proposed.push_back(image(static_cast<std::uint64_t>(100 + band * 6 + j),
                        2 - band));
        const int first = 3 + static_cast<int>(next() % 18u);
        const int second = 3 + static_cast<int>(next() % 18u);
        std::swap(proposed[static_cast<std::size_t>(first)],
                proposed[static_cast<std::size_t>(second)]);
        const bool shouldAdmit = referenceContiguous(proposed);
        const auto result = planner.stage(proposed.data(), proposed.size(), owns);
        if (shouldAdmit) {
            assert(result != Decision::Rejected);
            assert(planner.stagedValid());
            assert(planner.accept());
            previous = proposed;
            ++accepted;
        } else {
            assert(result == Decision::Rejected);
            assert(!planner.stagedValid());
            assert(planner.committed().size() == previous.size());
            for (std::size_t i = 0; i < previous.size(); ++i)
                assert(planner.committed()[i].id == previous[i].id);
            ++refused;
        }
    }
    assert(accepted > 500 && refused > 500);
    std::cout << "MayaGroupTreePlan independent paint-order oracle PASS "
              << accepted << " accepted, " << refused << " refused\n";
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
              << "one changed X setter per scene\n";
}
// No native COM calls are skipped until state is fully checked: pending
// dirty uploads, first group activation, stale/rejected frames and topology
// changes must all follow the original renderer rather than the fast path.
void groupedNoopGateProof() {
    constexpr std::array<Decision, 4> decisions{Decision::Rejected,
            Decision::Unchanged, Decision::Properties, Decision::Rebuild};
    int gates = 0;
    for (Decision decision : decisions)
        for (int group = 0; group < 2; ++group)
            for (int pending = 0; pending < 2; ++pending) {
                const bool eligible = GroupTreePlan::canFastNoop(
                        decision, group != 0, pending != 0);
                const bool reference = decision == Decision::Unchanged
                        && group != 0 && pending == 0;
                assert(eligible == reference);
                ++gates;
            }
    GroupTreePlan plan;
    std::vector<GroupTreeNode> nodes{group(1), image(100, 0)};
    auto decision = plan.stage(nodes.data(), nodes.size(), admits);
    assert(decision == Decision::Rebuild);
    assert(!GroupTreePlan::canFastNoop(decision, true, false));
    assert(plan.accept());
    decision = plan.stage(nodes.data(), nodes.size(), admits);
    assert(decision == Decision::Unchanged);
    assert(GroupTreePlan::canFastNoop(decision, true, false));
    assert(!GroupTreePlan::canFastNoop(decision, false, false));
    assert(!GroupTreePlan::canFastNoop(decision, true, true));
    assert(plan.accept()); // the fast path accepts the validated snapshot
    nodes[0].x = 8;
    decision = plan.stage(nodes.data(), nodes.size(), admits);
    assert(decision == Decision::Properties);
    assert(!GroupTreePlan::canFastNoop(decision, true, false));
    assert(plan.accept());
    nodes[1].id = 101;
    decision = plan.stage(nodes.data(), nodes.size(), admits);
    assert(decision == Decision::Rebuild);
    assert(!GroupTreePlan::canFastNoop(decision, true, false));
    assert(plan.accept());
    auto refuseImage = [](std::uint64_t) noexcept { return false; };
    decision = plan.stage(nodes.data(), nodes.size(), refuseImage);
    assert(decision == Decision::Rejected);
    assert(!GroupTreePlan::canFastNoop(decision, true, false));
    assert(plan.committedValid());
    plan.invalidate();
    decision = plan.stage(nodes.data(), nodes.size(), admits);
    assert(decision == Decision::Rebuild);
    assert(!GroupTreePlan::canFastNoop(decision, true, false));

    std::uint32_t seed = 0x7A7A5EEDu;
    std::uint32_t eligibleFrames = 0;
    for (int i = 0; i < 100000; ++i) {
        seed ^= seed << 13; seed ^= seed >> 17; seed ^= seed << 5;
        const Decision d = decisions[seed & 3u];
        const bool groupActive = (seed & 4u) != 0;
        const bool dirty = (seed & 8u) != 0;
        const bool fast = GroupTreePlan::canFastNoop(d, groupActive, dirty);
        assert(fast == (d == Decision::Unchanged && groupActive && !dirty));
        eligibleFrames += fast;
    }
    assert(gates == 16 && eligibleFrames > 0);
    std::cout << "MayaGroupNoopGate PASS: " << gates
              << " state combinations, 100000 seeded gates, fast "
              << eligibleFrames << "\n";
}
// Structural identity is already unique after a committed frame; a
// repeated no-op or property-only frame needs full ownership validation,
// but must not revisit the duplicate-ID sorter. Changed identity and
// explicit invalidation still require full duplicate refusal.
void committedIdentityReuseProof() {
    constexpr std::array<std::size_t, 5> lengths{{1, 128, 8192, 8193, 65536}};
    for (std::size_t count : lengths) {
        GroupTreePlan planner;
        std::vector<GroupTreeNode> nodes;
        nodes.reserve(count);
        nodes.push_back(group(1));
        for (std::size_t i = 1; i < count; ++i)
            nodes.push_back(image(100 + static_cast<std::uint64_t>(i), 0));
        assert(planner.stage(nodes.data(), nodes.size(), admits) == Decision::Rebuild);
        assert(planner.accept());
        for (int round = 0; round < 8; ++round) {
            assert(planner.stage(nodes.data(), nodes.size(), admits) == Decision::Unchanged);
            assert(planner.accept());
            nodes[0].x = static_cast<float>(round + 1);
            assert(planner.stage(nodes.data(), nodes.size(), admits) == Decision::Properties);
            assert(planner.propertyDelta(0) == GroupTreePlan::PROP_X);
            assert(planner.accept());
        }
        if (count >= 3) {
            auto duplicate = nodes;
            duplicate.back().id = duplicate[duplicate.size() - 2].id;
            assert(planner.stage(duplicate.data(), duplicate.size(), admits)
                    == Decision::Rejected);
            assert(planner.committedValid());
            std::swap(nodes[1], nodes[2]);
            assert(planner.stage(nodes.data(), nodes.size(), admits) == Decision::Rebuild);
            assert(planner.accept());
        }
        planner.invalidate();
        assert(planner.stage(nodes.data(), nodes.size(), admits) == Decision::Rebuild);
        assert(planner.accept());
    }
    std::cout << "MayaGroupCommittedIdentityReuse PASS 1,128,8192,8193,65536 nodes\n";
}
} // namespace
int main() {
    contracts();
    differential();
    independentOrderOracle();
    setterBudgetProof();
    groupedNoopGateProof();
    committedIdentityReuseProof();
}
