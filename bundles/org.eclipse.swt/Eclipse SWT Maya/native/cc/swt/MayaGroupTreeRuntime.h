/*******************************************************************************
 * Copyright (c) 2026 Synexia and contributors.
 * SPDX-License-Identifier: Apache-2.0 OR EPL-2.0
 *******************************************************************************/
#ifndef SWT_MAYA_GROUP_TREE_RUNTIME_H
#define SWT_MAYA_GROUP_TREE_RUNTIME_H

// Included *inside* MayaComposition.cc's native owner namespace after the
// existing typed Layer, Composition and frame transaction definitions.
// No separate renderer, native child widget or JNI owner is introduced.

inline HRESULT setGroupedVisualProperties(IDCompositionVisual *visual,
        IDCompositionEffectGroup *effect, const swt_maya::GroupTreeNode &node,
        std::uint8_t bits) noexcept {
    HRESULT hr = S_OK;
    if ((bits & swt_maya::GroupTreePlan::PROP_X) != 0) hr = visual->SetOffsetX(node.x);
    if (SUCCEEDED(hr) && (bits & swt_maya::GroupTreePlan::PROP_Y) != 0)
        hr = visual->SetOffsetY(node.y);
    if (SUCCEEDED(hr) && (bits & swt_maya::GroupTreePlan::PROP_OPACITY) != 0)
        hr = effect->SetOpacity(node.opacity);
    if (SUCCEEDED(hr) && (bits & swt_maya::GroupTreePlan::PROP_CLIP) != 0) {
        if (node.clipped) {
            const D2D_RECT_F clip = {node.clipLeft, node.clipTop,
                    node.clipRight, node.clipBottom};
            hr = visual->SetClip(clip);
        } else {
            hr = visual->SetClip(static_cast<IDCompositionClip *>(nullptr));
        }
    }
    return hr;
}

inline jint applyGroupNativeFrame(Composition *c,
        const std::vector<swt_maya::GroupTreeNode> &nodes) noexcept {
    if (c->activeGroupFrame != 0 || c->activeApplyDepth != 0) return E_UNEXPECTED;
    ++c->activeGroupFrame;
    struct Guard {
        Composition *composition;
        ~Guard() { --composition->activeGroupFrame; }
    } guard{c};
    c->telemetry.attemptFrame();
    const HRESULT health = checkNativeDevice(c);
    if (FAILED(health)) {
        invalidateFrameCache(c);
        c->telemetry.rejectFrame();
        return health;
    }
    const auto decision = c->groupTree.stage(nodes.data(), nodes.size(),
            [c](std::uint64_t id) noexcept {
                Layer *image = lookupFrameLayer(id);
                return image && image->owner == c && image->initialized;
            });
    using Decision = swt_maya::GroupTreePlan::Decision;
    if (decision == Decision::Rejected) {
        c->telemetry.rejectFrame();
        return E_INVALIDARG; // no COM property or topology mutation
    }
    // Group IDs are local to one composition, distinct from typed image tokens.
    // No group ID can impersonate a live image Layer native handle.
    for (const auto &node : nodes) {
        if (node.kind == swt_maya::GroupTreeNode::Group && (node.id >> 56) != 0) {
            c->telemetry.rejectFrame();
            return E_INVALIDARG;
        }
    }
    // No-op frames have already passed device-health, all input validation,
    // typed image ownership and group-ID namespace checks. Native visuals
    // remain unchanged, and no surface upload is pending: skip pointer-lane
    // allocations, COM lookups and repeated legacy cache invalidation.
    if (swt_maya::GroupTreePlan::canFastNoop(decision, c->groupMode,
            c->pendingSurfaceCommit)) {
        if (!c->groupTree.accept()) {
            invalidateFrameCache(c);
            c->telemetry.rejectFrame();
            return E_FAIL;
        }
        c->frameDelta.invalidate();
        c->telemetry.noopFrame();
        return S_OK;
    }
    const bool rebuild = decision == Decision::Rebuild || !c->groupMode;
    const bool update = rebuild || decision == Decision::Properties;
    const bool changed = update || c->pendingSurfaceCommit;
    std::vector<GroupVisual> created;
    try {
        std::size_t groupCount = 0;
        for (const auto &n : nodes)
            if (n.kind == swt_maya::GroupTreeNode::Group) ++groupCount;
        if (rebuild) created.reserve(groupCount);
        std::vector<IDCompositionVisual *> visuals(nodes.size(), nullptr);
        std::vector<IDCompositionEffectGroup *> effects(nodes.size(), nullptr);
        HRESULT hr = S_OK;
        if (rebuild) {
            for (const auto &node : nodes) {
                if (node.kind != swt_maya::GroupTreeNode::Group) continue;
                GroupVisual group;
                group.id = node.id;
                hr = c->device->CreateVisual(&group.visual);
                if (SUCCEEDED(hr)) hr = c->device->CreateEffectGroup(&group.effect);
                if (SUCCEEDED(hr)) hr = group.visual->SetEffect(group.effect);
                // LAYER isolates all overlapping child pixels before applying
                // group alpha. Windows 8 already defaults to LAYER when the
                // Windows 8.1 Visual2 extension is not available.
                if (SUCCEEDED(hr)) {
                    IDCompositionVisual2 *v2 = nullptr;
                    if (SUCCEEDED(group.visual->QueryInterface(__uuidof(IDCompositionVisual2),
                            reinterpret_cast<void **>(&v2)))) {
                        hr = v2->SetOpacityMode(DCOMPOSITION_OPACITY_MODE_LAYER);
                        release(v2);
                    }
                }
                if (FAILED(hr)) {
                    release(group.effect);
                    release(group.visual);
                    break;
                }
                created.push_back(group);
            }
            if (SUCCEEDED(hr) && !c->groupRoot)
                hr = c->device->CreateVisual(&c->groupRoot);
        }
        if (SUCCEEDED(hr)) {
            std::size_t cursor = 0;
            for (std::size_t i = 0; i < nodes.size(); ++i) {
                const auto &node = nodes[i];
                if (node.kind == swt_maya::GroupTreeNode::Group) {
                    GroupVisual &g = rebuild ? created[cursor] : c->groupVisuals[cursor];
                    if (g.id != node.id || !g.visual || !g.effect) {
                        hr = E_FAIL;
                        break;
                    }
                    visuals[i] = g.visual;
                    effects[i] = g.effect;
                    ++cursor;
                } else {
                    Layer *layer = lookupFrameLayer(node.id);
                    if (!layer || layer->owner != c || !layer->visual || !layer->effect) {
                        hr = E_INVALIDARG;
                        break;
                    }
                    visuals[i] = layer->visual;
                    effects[i] = layer->effect;
                }
            }
        }
        if (SUCCEEDED(hr) && rebuild) {
            // Detach all prior parents BEFORE reattaching borrowed image
            // visuals. AddVisual rejects an already-parented child.
            c->groupMode = true; // retain cleanup obligation even on failure
            hr = c->root->RemoveAllVisuals();
            if (SUCCEEDED(hr) && c->groupRoot)
                hr = c->groupRoot->RemoveAllVisuals();
            for (GroupVisual &old : c->groupVisuals) {
                if (FAILED(hr)) break;
                hr = old.visual->RemoveAllVisuals();
            }
        }
        if (SUCCEEDED(hr) && update) {
            for (std::size_t i = 0; i < nodes.size(); ++i) {
                const std::uint8_t bits = rebuild ? swt_maya::GroupTreePlan::PROP_ALL
                        : c->groupTree.propertyDelta(i);
                if (bits == 0) continue; // unchanged siblings cause no COM setter work
                hr = setGroupedVisualProperties(visuals[i], effects[i], nodes[i], bits);
                if (FAILED(hr)) break;
                if (rebuild && nodes[i].kind == swt_maya::GroupTreeNode::Image) {
                    // A prior scene-v1 affine transform needs one identity reset
                    // on structural admission, not on each native animation step.
                    const D2D_MATRIX_3X2_F identity = {1, 0, 0, 1, 0, 0};
                    hr = visuals[i]->SetTransform(identity);
                    if (FAILED(hr)) break;
                }
            }
        }
        if (SUCCEEDED(hr) && rebuild) {
            for (std::size_t i = 0; i < nodes.size(); ++i) {
                if (!nodes[i].visible) continue;
                IDCompositionVisual *parent = nodes[i].parent == -1 ? c->groupRoot
                    : visuals[static_cast<std::size_t>(nodes[i].parent)];
                // The input is parent-first and ordered bottom-to-top;
                // FALSE+null appends the child in front of previous siblings.
                hr = parent->AddVisual(visuals[i], FALSE, nullptr);
                if (FAILED(hr)) break;
            }
            if (SUCCEEDED(hr)) hr = c->root->AddVisual(c->groupRoot, FALSE, nullptr);
        }
        if (SUCCEEDED(hr) && changed) {
            hr = c->device->Commit();
            if (FAILED(hr)) c->telemetry.failedCommit();
        }
        if (SUCCEEDED(hr)) {
            if (rebuild) {
                c->groupVisuals.swap(created);
                releaseGroupVisuals(created); // old groups, detached before Commit
                c->groupMode = true;
            }
            c->groupTree.accept(); // cannot allocate after Commit
            c->frameDelta.invalidate();
            if (changed) {
                c->pendingSurfaceCommit = false;
                c->telemetry.committedFrame(rebuild);
            } else c->telemetry.noopFrame();
            for (const auto &node : nodes) {
                if (node.kind != swt_maya::GroupTreeNode::Image) continue;
                Layer *layer = lookupFrameLayer(node.id);
                layer->committedProperties.invalidate();
                layer->committedScene.invalidate();
                // The legacy flat path MUST clear the last grouped clip
                // (even though the group path already reset the matrix).
                layer->sceneMayBeActive = true;
            }
        } else {
            invalidateFrameCache(c);
            c->telemetry.rejectFrame();
            // Best-effort release of staged *new* COM children; do not Commit
            // a partially validated or failed tree as a successful frame.
            if (rebuild) {
                if (c->groupRoot) c->groupRoot->RemoveAllVisuals();
                for (GroupVisual &entry : created)
                    if (entry.visual) entry.visual->RemoveAllVisuals();
            }
        }
        releaseGroupVisuals(created);
        return hr;
    } catch (const std::bad_alloc &) {
        invalidateFrameCache(c);
        c->telemetry.rejectFrame();
        releaseGroupVisuals(created);
        return E_OUTOFMEMORY;
    } catch (...) {
        invalidateFrameCache(c);
        c->telemetry.rejectFrame();
        releaseGroupVisuals(created);
        return E_FAIL;
    }
}
#endif // SWT_MAYA_GROUP_TREE_RUNTIME_H
