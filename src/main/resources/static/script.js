(() => {
    "use strict";

    const API_BASE = "/api";
    const POLL_INTERVAL_MS = 450;

    let selectedElevatorId = "A";
    let currentState = null;
    let userPausedAutoRun = false;
    let pollTimer = null;

    // DOM Elements
    const elConn = document.getElementById("connection-status");
    const elConnText = document.getElementById("connection-text");
    const elTick = document.getElementById("tick-counter");
    const elSpeed = document.getElementById("speed-select");
    const elBtnAuto = document.getElementById("btn-autorun");
    const elAutoIcon = document.getElementById("autorun-icon");
    const elAutoLabel = document.getElementById("autorun-label");
    const elBtnStep = document.getElementById("btn-step");
    const elBtnReset = document.getElementById("btn-reset");

    const elReqPax = document.getElementById("request-passengers");
    const elDestPax = document.getElementById("dest-passengers");

    const elQueueList = document.getElementById("queue-list");
    const elPendingCount = document.getElementById("pending-count");
    const elCompletedCount = document.getElementById("completed-count");
    const elLogList = document.getElementById("log-list");
    const elToastContainer = document.getElementById("toast-container");

    async function apiFetch(path, options = {}) {
        const res = await fetch(`${API_BASE}${path}`, {
            headers: { "Content-Type": "application/json" },
            ...options
        });

        const data = await res.json().catch(() => ({}));
        if (!res.ok) {
            const msg = data.message || `Request failed (${res.status})`;
            const err = new Error(msg);
            err.status = res.status;
            throw err;
        }
        return data;
    }

    function showToast(message, type = "info") {
        while (elToastContainer.children.length >= 2) {
            elToastContainer.firstElementChild.remove();
        }
        const toast = document.createElement("div");
        toast.className = `toast ${type}`;
        toast.textContent = message;
        elToastContainer.appendChild(toast);
        setTimeout(() => {
            toast.style.opacity = "0";
            toast.style.transform = "translateY(6px)";
            toast.style.transition = "all 0.2s ease";
            setTimeout(() => toast.remove(), 220);
        }, 2800);
    }

    function setConnection(online) {
        elConn.classList.toggle("online", online);
        elConn.classList.toggle("offline", !online);
        elConnText.textContent = online ? "Backend Online" : "Disconnected";
    }

    function getFloorHeight() {
        const sampleRow = document.querySelector(".floor-row");
        return sampleRow ? sampleRow.getBoundingClientRect().height : 98;
    }

    function directionArrow(direction) {
        if (direction === "UP") return "↑";
        if (direction === "DOWN") return "↓";
        return "—";
    }

    function formatTime(isoString) {
        try {
            const d = new Date(isoString);
            return d.toLocaleTimeString([], { hour12: false, hour: "2-digit", minute: "2-digit", second: "2-digit" });
        } catch {
            return "";
        }
    }

    function badgeClassFor(availabilityLabel) {
        switch (availabilityLabel) {
            case "AVAILABLE": return "badge-available";
            case "IN_SERVICE": return "badge-in-service";
            case "BOARDING": return "badge-boarding";
            case "FULL": return "badge-full";
            case "MAINTENANCE": return "badge-maintenance";
            default: return "badge-available";
        }
    }

    function render(state) {
        currentState = state;
        const maxFloor = state.maxFloor || 5;
        const floorHeight = getFloorHeight();

        elTick.textContent = `Tick ${state.tickCount}`;

        // Auto-run button state
        if (state.autoRun) {
            elBtnAuto.classList.add("running");
            elAutoIcon.textContent = "❚❚";
            elAutoLabel.textContent = "Pause";
        } else {
            elBtnAuto.classList.remove("running");
            elAutoIcon.textContent = "▶";
            elAutoLabel.textContent = "Auto-Run";
        }

        // Clear shaft cell queued markers & call highlights
        document.querySelectorAll(".shaft-cell").forEach(cell => {
            cell.classList.remove("queued-a", "queued-b");
        });
        document.querySelectorAll(".call-btn").forEach(btn => {
            btn.classList.remove("active", "active-a", "active-b");
        });

        // Mark active hall call buttons
        (state.pendingRequests || []).forEach(req => {
            const btn = document.getElementById(`call-${req.floor}-${req.direction}`);
            if (!btn) return;
            if (req.assignedElevatorId === "A") {
                btn.classList.add("active-a");
            } else if (req.assignedElevatorId === "B") {
                btn.classList.add("active-b");
            } else {
                btn.classList.add("active");
            }
        });

        // Render each elevator car & status card
        (state.elevators || []).forEach(elev => {
            const id = elev.id;
            const car = document.getElementById(`car-${id}`);
            if (car) {
                const offsetFloors = maxFloor - elev.currentFloor;
                car.style.transform = `translateY(${offsetFloors * floorHeight}px)`;
                car.classList.toggle("doors-open", elev.doorStatus === "OPEN");
                car.classList.toggle("is-full", elev.full);
                car.classList.toggle("is-maintenance", elev.operationalStatus === "MAINTENANCE");
                car.setAttribute("aria-label", `${elev.name} at Floor ${elev.currentFloor}, ${elev.direction}, doors ${elev.doorStatus}, ${elev.passengerCount} of ${elev.maxCapacity} passengers`);

                document.getElementById(`car-dir-${id}`).textContent = directionArrow(elev.direction);
                document.getElementById(`car-pax-${id}`).textContent = `${elev.passengerCount}/${elev.maxCapacity}`;
                document.getElementById(`car-door-${id}`).textContent =
                    elev.operationalStatus === "MAINTENANCE"
                        ? "MAINT"
                        : elev.full
                            ? `FULL · ${elev.doorStatus}`
                            : elev.doorStatus;
            }

            // Mark queued stops in the shaft cells
            elev.destinationFloors.forEach(f => {
                const cell = document.querySelector(`.shaft-cell[data-shaft="${id}"][data-floor="${f}"]`);
                if (cell) {
                    cell.classList.add(id === "A" ? "queued-a" : "queued-b");
                }
            });

            // Status card updates
            const badge = document.getElementById(`badge-${id}`);
            badge.textContent = elev.availabilityLabel.replace("_", " ");
            badge.className = `state-badge ${badgeClassFor(elev.availabilityLabel)}`;

            document.getElementById(`floor-${id}`).textContent = elev.currentFloor;
            document.getElementById(`dir-${id}`).textContent = `${directionArrow(elev.direction)} ${elev.direction}`;
            document.getElementById(`doors-${id}`).textContent = elev.doorStatus;

            const capPct = elev.maxCapacity > 0 ? Math.min(100, (elev.passengerCount / elev.maxCapacity) * 100) : 0;
            document.getElementById(`cap-text-${id}`).textContent = `${elev.passengerCount} / ${elev.maxCapacity}`;
            const capFill = document.getElementById(`cap-fill-${id}`);
            capFill.style.width = `${capPct}%`;
            capFill.classList.toggle("full", elev.full);
            document.getElementById(`cap-bar-wrap-${id}`).setAttribute("aria-valuenow", elev.passengerCount);

            const stopsContainer = document.getElementById(`stops-${id}`);
            if (elev.destinationFloors.length === 0) {
                stopsContainer.innerHTML = `<span class="chip-empty">None</span>`;
            } else {
                const chipClass = id === "A" ? "stop-chip-a" : "stop-chip-b";
                stopsContainer.innerHTML = elev.destinationFloors
                    .map(f => `<span class="stop-chip ${chipClass}">F${f}</span>`)
                    .join("");
            }

            const doorBtn = document.getElementById(`door-toggle-${id}`);
            doorBtn.textContent = elev.doorStatus === "OPEN" ? "Close Door" : "Open Door";
            doorBtn.dataset.nextDoor = elev.doorStatus === "OPEN" ? "CLOSE" : "OPEN";

            const maintBtn = document.getElementById(`maint-toggle-${id}`);
            const isMaint = elev.operationalStatus === "MAINTENANCE";
            maintBtn.classList.toggle("is-active", isMaint);
            maintBtn.textContent = isMaint ? "Resume" : "Maint.";
            maintBtn.dataset.nextMaint = String(!isMaint);
        });

        // Update Cabin Destination Pad highlight for selected elevator
        const selected = (state.elevators || []).find(e => e.id === selectedElevatorId);
        document.querySelectorAll(".pad-btn").forEach(btn => {
            const floor = Number(btn.dataset.dest);
            btn.classList.remove("queued-a", "queued-b", "current-here");
            if (selected) {
                if (selected.destinationFloors.includes(floor)) {
                    btn.classList.add(selectedElevatorId === "A" ? "queued-a" : "queued-b");
                }
                if (selected.currentFloor === floor) {
                    btn.classList.add("current-here");
                }
            }
        });

        // Render Request Queue
        const pending = state.pendingRequests || [];
        elPendingCount.textContent = pending.length;
        elCompletedCount.textContent = state.completedRequestCount || 0;

        if (pending.length === 0) {
            elQueueList.innerHTML = `<p class="empty-state">No pending floor requests. All elevators are standing by.</p>`;
        } else {
            elQueueList.innerHTML = pending.map(req => {
                const assignClass = req.assignedElevatorId === "A"
                    ? "assign-a"
                    : req.assignedElevatorId === "B"
                        ? "assign-b"
                        : "assign-none";
                const assignLabel = req.assignedElevatorId
                    ? `Elevator ${req.assignedElevatorId}`
                    : "Waiting (Queued)";
                const paxLabel = req.passengerCount === 1 ? "1 pax" : `${req.passengerCount} pax`;
                return `
                    <div class="queue-item">
                        <div class="queue-left">
                            <span class="mono">Floor ${req.floor}</span>
                            <span class="dir-tag">${directionArrow(req.direction)} ${req.direction}</span>
                            <span class="panel-meta">${paxLabel}</span>
                        </div>
                        <span class="assign-tag ${assignClass}">${assignLabel}</span>
                    </div>
                `;
            }).join("");
        }

        // Render Activity Log
        const logs = state.logs || [];
        elLogList.innerHTML = logs.map(entry => {
            const safeMsg = escapeHtml(entry.message);
            return `
                <div class="log-entry level-${escapeHtml(entry.level)}">
                    <span class="log-time">${formatTime(entry.timestamp)}</span>
                    <span class="log-msg">${safeMsg}</span>
                </div>
            `;
        }).join("");
    }

    function escapeHtml(text) {
        const div = document.createElement("div");
        div.textContent = text ?? "";
        return div.innerHTML;
    }

    async function refreshStatus() {
        try {
            const state = await apiFetch("/status");
            setConnection(true);
            render(state);
        } catch {
            setConnection(false);
        }
    }

    async function ensureAutoRunIfNotPaused() {
        if (!currentState || currentState.autoRun || userPausedAutoRun) {
            return;
        }
        try {
            const intervalMs = Number(elSpeed.value) || 1200;
            const state = await apiFetch("/simulation/start", {
                method: "POST",
                body: JSON.stringify({ intervalMs })
            });
            render(state);
        } catch {
            // Non-fatal: user can still step manually.
        }
    }

    // Event bindings
    document.querySelectorAll(".call-btn").forEach(btn => {
        btn.addEventListener("click", async () => {
            const floor = Number(btn.dataset.floor);
            const direction = btn.dataset.direction;
            const passengerCount = Number(elReqPax.value) || 1;
            try {
                const res = await apiFetch("/elevators/request", {
                    method: "POST",
                    body: JSON.stringify({ floor, direction, passengerCount })
                });
                render(res.systemStatus);
                showToast(res.message, res.duplicate ? "warn" : (res.assignedElevatorId ? "success" : "warn"));
                if (res.assignedElevatorId) {
                    await ensureAutoRunIfNotPaused();
                }
            } catch (err) {
                showToast(err.message, "error");
            }
        });
    });

    document.querySelectorAll(".seg-btn").forEach(btn => {
        btn.addEventListener("click", () => {
            selectedElevatorId = btn.dataset.select;
            document.getElementById("select-elev-A").className =
                selectedElevatorId === "A" ? "seg-btn active-a" : "seg-btn";
            document.getElementById("select-elev-B").className =
                selectedElevatorId === "B" ? "seg-btn active-b" : "seg-btn";
            document.getElementById("select-elev-A").setAttribute("aria-selected", String(selectedElevatorId === "A"));
            document.getElementById("select-elev-B").setAttribute("aria-selected", String(selectedElevatorId === "B"));
            if (currentState) render(currentState);
        });
    });

    document.querySelectorAll(".pad-btn").forEach(btn => {
        btn.addEventListener("click", async () => {
            const floor = Number(btn.dataset.dest);
            const passengerCount = Number(elDestPax.value) || 0;
            try {
                const res = await apiFetch(`/elevators/${selectedElevatorId}/destination`, {
                    method: "POST",
                    body: JSON.stringify({ floor, passengerCount })
                });
                render(res.systemStatus);
                showToast(res.message, res.duplicate ? "warn" : "success");
                await ensureAutoRunIfNotPaused();
            } catch (err) {
                showToast(err.message, "error");
                await refreshStatus();
            }
        });
    });

    document.querySelectorAll(".card-actions .mini-btn").forEach(btn => {
        btn.addEventListener("click", async () => {
            const id = btn.dataset.elevator;
            const action = btn.dataset.action;
            try {
                let res;
                if (action === "enter") {
                    res = await apiFetch(`/elevators/${id}/passengers`, {
                        method: "POST",
                        body: JSON.stringify({ action: "ENTER", count: 1 })
                    });
                } else if (action === "exit") {
                    res = await apiFetch(`/elevators/${id}/passengers`, {
                        method: "POST",
                        body: JSON.stringify({ action: "EXIT", count: 1 })
                    });
                } else if (action === "door") {
                    res = await apiFetch(`/elevators/${id}/doors`, {
                        method: "POST",
                        body: JSON.stringify({ action: btn.dataset.nextDoor || "OPEN" })
                    });
                } else if (action === "maint") {
                    const maintenance = btn.dataset.nextMaint === "true";
                    res = await apiFetch(`/elevators/${id}/maintenance`, {
                        method: "POST",
                        body: JSON.stringify({ maintenance })
                    });
                }
                if (res) {
                    render(res.systemStatus);
                    showToast(res.message, action === "maint" ? "warn" : "info");
                }
            } catch (err) {
                showToast(err.message, "error");
                await refreshStatus();
            }
        });
    });

    // Steppers
    document.getElementById("req-pax-dec").addEventListener("click", () => {
        elReqPax.value = Math.max(1, Number(elReqPax.value) - 1);
    });
    document.getElementById("req-pax-inc").addEventListener("click", () => {
        elReqPax.value = Math.min(12, Number(elReqPax.value) + 1);
    });
    document.getElementById("dest-pax-dec").addEventListener("click", () => {
        elDestPax.value = Math.max(0, Number(elDestPax.value) - 1);
    });
    document.getElementById("dest-pax-inc").addEventListener("click", () => {
        elDestPax.value = Math.min(10, Number(elDestPax.value) + 1);
    });

    // Simulation toolbar
    elBtnAuto.addEventListener("click", async () => {
        try {
            if (currentState && currentState.autoRun) {
                userPausedAutoRun = true;
                const state = await apiFetch("/simulation/stop", { method: "POST" });
                render(state);
                showToast("Auto-simulation paused. Use Step +1 for manual ticks.", "info");
            } else {
                userPausedAutoRun = false;
                const intervalMs = Number(elSpeed.value) || 1200;
                const state = await apiFetch("/simulation/start", {
                    method: "POST",
                    body: JSON.stringify({ intervalMs })
                });
                render(state);
                showToast("Auto-simulation running.", "success");
            }
        } catch (err) {
            showToast(err.message, "error");
        }
    });

    elSpeed.addEventListener("change", async () => {
        if (currentState && currentState.autoRun) {
            try {
                const state = await apiFetch("/simulation/start", {
                    method: "POST",
                    body: JSON.stringify({ intervalMs: Number(elSpeed.value) })
                });
                render(state);
            } catch (err) {
                showToast(err.message, "error");
            }
        }
    });

    elBtnStep.addEventListener("click", async () => {
        try {
            const state = await apiFetch("/simulation/step", { method: "POST" });
            render(state);
        } catch (err) {
            showToast(err.message, "error");
        }
    });

    elBtnReset.addEventListener("click", async () => {
        try {
            userPausedAutoRun = false;
            const state = await apiFetch("/simulation/reset", { method: "POST" });
            render(state);
            showToast("Simulation reset to initial state.", "info");
        } catch (err) {
            showToast(err.message, "error");
        }
    });

    // Recompute car transform smoothly on resize
    window.addEventListener("resize", () => {
        if (currentState) render(currentState);
    });

    // Initial load & polling
    refreshStatus();
    pollTimer = setInterval(refreshStatus, POLL_INTERVAL_MS);
    window.addEventListener("beforeunload", () => {
        if (pollTimer) clearInterval(pollTimer);
    });
})();
