/*******************************************************************************
 * Copyright (c) 2026 Synexia and contributors.
 * SPDX-License-Identifier: Apache-2.0 OR EPL-2.0
 *******************************************************************************/
#include "../MayaGroupFrameScratch.h"
#include <algorithm>
#include <array>
#include <cassert>
#include <cstdint>
#include <iostream>
#include <limits>
#include <vector>

using Packet = swt_maya::GroupFrameScratch<std::int64_t, std::int32_t, float>;
using swt_maya::GroupTreePlan;
using swt_maya::GroupTreeNode;

static void populate(Packet &packet, std::size_t count) {
    assert(packet.prepare(count));
    for (std::size_t i = 0; i < count; ++i) {
        packet.ids[i] = static_cast<std::int64_t>(100 + i);
        packet.parents[i] = -1;
        packet.flags[i] = (i % 3 == 0 ? GroupTreeNode::Group : GroupTreeNode::Image) | 0x100;
        packet.properties[i * Packet::PROPS] = static_cast<float>(i % 100);
        packet.properties[i * Packet::PROPS + 1] = static_cast<float>(i % 10);
        packet.properties[i * Packet::PROPS + 2] = 0.5f;
    }
}

static void contracts() {
    Packet packet;
    assert(!packet.prepare(GroupTreePlan::MAX_NODES + 1));
    assert(packet.prepare(0) && packet.decode() && packet.nodes.empty());
    populate(packet, 2);
    packet.ids[0] = 7;
    packet.ids[1] = static_cast<std::int64_t>(0x3200000000000123ULL);
    packet.parents[1] = 0;
    packet.flags[1] = GroupTreeNode::Image | 0x100 | 0x200;
    const std::size_t p = Packet::PROPS;
    packet.properties[p + 3] = 1.0f;
    packet.properties[p + 4] = 2.0f;
    packet.properties[p + 5] = 20.0f;
    packet.properties[p + 6] = 30.0f;
    assert(packet.decode());
    assert(packet.nodes[0].id == 7 && packet.nodes[0].parent == -1);
    assert(packet.nodes[1].id == 0x3200000000000123ULL);
    assert(packet.nodes[1].parent == 0 && packet.nodes[1].visible == 1);
    assert(packet.nodes[1].clipped == 1 && packet.nodes[1].clipLeft == 1.0f);
    assert(packet.nodes[1].clipBottom == 30.0f);
    GroupTreePlan planner;
    auto ownsImage = [](std::uint64_t id) noexcept { return id == 0x3200000000000123ULL; };
    assert(planner.stage(packet.nodes.data(), 2, ownsImage) == GroupTreePlan::Decision::Rebuild);
    assert(planner.accept());
    packet.flags[1] |= 0x400;
    assert(!packet.decode()); // reject reserved flags before COM or planner mutation
    assert(planner.committedValid() && planner.committed().size() == 2);
    packet.flags[1] &= ~0x400;
    assert(packet.decode());
    assert(planner.stage(packet.nodes.data(), 2, ownsImage) == GroupTreePlan::Decision::Unchanged);
    assert(planner.accept());
    packet.properties[2] = std::numeric_limits<float>::quiet_NaN();
    assert(packet.decode()); // geometry validity belongs to the existing planner
    assert(planner.stage(packet.nodes.data(), 2, ownsImage) == GroupTreePlan::Decision::Rejected);
    assert(planner.committedValid());
    populate(packet, GroupTreePlan::MAX_NODES);
    assert(packet.decode()); // bounded exact maximum without count * PROPS overflow
    assert(!packet.prepare(GroupTreePlan::MAX_NODES + 1));
    assert(packet.nodes.size() == GroupTreePlan::MAX_NODES);
}

static void stableWarmCapacities() {
    Packet packet;
    populate(packet, 2048);
    std::array<std::size_t,5> capacity{packet.ids.capacity(), packet.parents.capacity(),
        packet.flags.capacity(), packet.properties.capacity(), packet.nodes.capacity()};
    std::uint32_t seed = 0xBADF00Du;
    auto next = [&seed]() noexcept { seed ^= seed << 13; seed ^= seed >> 17; seed ^= seed << 5; return seed; };
    for (int frame = 0; frame < 100000; ++frame) {
        const std::size_t count = 1 + next() % 2048;
        populate(packet, count);
        const std::size_t row = next() % count;
        packet.flags[row] |= ((next() & 1u) ? 0x200 : 0);
        assert(packet.decode());
        assert(packet.nodes[row].id == 100 + row);
        assert(packet.nodes[row].x == static_cast<float>(row % 100));
        assert(packet.ids.capacity() == capacity[0]);
        assert(packet.parents.capacity() == capacity[1]);
        assert(packet.flags.capacity() == capacity[2]);
        assert(packet.properties.capacity() == capacity[3]);
        assert(packet.nodes.capacity() == capacity[4]);
    }
    std::cout << "MayaGroupFrameScratchTest PASS 100000 warm frames, zero vector capacity growth\n";
}
int main() { contracts(); stableWarmCapacities(); }
