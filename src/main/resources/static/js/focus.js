(function (root) {
    "use strict";

    function formatClock(seconds) {
        const safe = Math.max(0, Math.floor(seconds));
        const hours = Math.floor(safe / 3600);
        const minutes = Math.floor((safe % 3600) / 60);
        const remainder = safe % 60;
        const pad = value => String(value).padStart(2, "0");
        return (hours ? pad(hours) + ":" : "") + pad(minutes) + ":" + pad(remainder);
    }

    function clockState(started, planned, stopwatch, pausedAt, pausedSeconds, now) {
        const elapsed = Math.max(0, Math.floor(((pausedAt ?? now) - started) / 1000) - pausedSeconds);
        const remaining = Math.max(0, planned - elapsed);
        return {
            display: formatClock(stopwatch ? elapsed : remaining),
            percent: stopwatch ? 0 : Math.min(100, Math.floor(elapsed * 100 / Math.max(planned, 1))),
            due: pausedAt === null && !stopwatch && remaining === 0
        };
    }

    function initialize(document, window) {
        document.querySelectorAll(".focus-preset").forEach(button => button.addEventListener("click", () => {
            const form = document.getElementById("focusStartForm");
            document.getElementById("focusType").value = button.dataset.type;
            document.getElementById("focusSeconds").value = button.dataset.custom
                ? Number(document.getElementById("customFocusMinutes").value) * 60 : button.dataset.seconds;
            form.requestSubmit();
        }));

        const card = document.querySelector(".focus-card");
        if (card) {
            const started = Date.parse(card.dataset.started);
            const planned = Number(card.dataset.planned);
            const stopwatch = card.dataset.type === "STOPWATCH";
            const pausedAt = card.dataset.pausedAt ? Date.parse(card.dataset.pausedAt) : null;
            const pausedSeconds = Number(card.dataset.pausedSeconds || 0);
            const timer = document.getElementById("timer");
            const progress = document.getElementById("focusProgress");
            const bar = progress?.parentElement;
            const form = card.querySelector(".finish-session-form");
            let sent = false;
            function tick() {
                const state = clockState(started, planned, stopwatch, pausedAt, pausedSeconds, Date.now());
                timer.textContent = state.display;
                if (bar) {
                    progress.style.width = state.percent + "%";
                    bar.setAttribute("aria-valuenow", String(state.percent));
                }
                if (state.due && !sent) {
                    sent = true;
                    document.getElementById("timer-state").textContent = "Session completed. Saving it now…";
                    form.requestSubmit();
                }
            }
            tick();
            if (pausedAt === null) window.setInterval(tick, 1000);
        }

        const timer = document.getElementById("elapsedTimer");
        if (timer) {
            const started = Date.parse(timer.dataset.start);
            function update() {
                const seconds = Math.max(0, Math.floor((Date.now() - started) / 1000));
                timer.textContent = String(Math.floor(seconds / 3600)).padStart(2, "0") + ":" +
                    String(Math.floor((seconds % 3600) / 60)).padStart(2, "0") + ":" +
                    String(seconds % 60).padStart(2, "0");
            }
            update();
            window.setInterval(update, 1000);
        }
    }

    if (typeof module !== "undefined" && module.exports) module.exports = { formatClock, clockState };
    else initialize(root.document, root);
})(globalThis);
