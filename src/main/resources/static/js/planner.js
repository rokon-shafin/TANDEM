(function () {
    "use strict";
    const canvas = document.getElementById("timelineCanvas");
    const nowLine = document.getElementById("nowLine");
    const date = document.getElementById("plannerDate")?.value;
    const main = document.querySelector("main");
    const zone = main?.dataset.timezone || "Asia/Dhaka";
    const clock = document.getElementById("plannerClock");
    function clockFormats(timeZone) {
        return {
            display: new Intl.DateTimeFormat("en", { hour: "numeric", minute: "2-digit", timeZone }),
            parts: new Intl.DateTimeFormat("en-GB", {
                year: "numeric", month: "2-digit", day: "2-digit",
                hour: "2-digit", minute: "2-digit", hourCycle: "h23", timeZone
            })
        };
    }
    let formats;
    try {
        formats = clockFormats(zone);
    } catch (_) {
        formats = clockFormats("UTC");
        if (clock) clock.title = "Time zone unavailable. Showing UTC.";
    }

    function arrange() {
        if (!canvas || !globalThis.TandemPlannerLayout) return;
        const events = [...canvas.querySelectorAll(".timeline-event")];
        const entries = events.map((element, key) => ({ key, start: element.dataset.start, end: element.dataset.end }));
        for (const item of TandemPlannerLayout.layout(entries)) {
            const element = events[item.key];
            element.style.top = item.top + "px";
            element.style.height = item.height + "px";
            element.style.left = "calc(" + item.lane * 100 / item.laneCount + "% + 4px)";
            element.style.width = "calc(" + 100 / item.laneCount + "% - 10px)";
            element.style.zIndex = "1";
            element.classList.toggle("overdue-event", element.dataset.overdue === "true");
            element.classList.toggle("current-event", element.dataset.status === "IN_PROGRESS");
        }
    }
    function tick() {
        const now = new Date();
        if (clock) clock.textContent = formats.display.format(now);
        if (!nowLine) return;
        const parts = Object.fromEntries(formats.parts.formatToParts(now).map(part => [part.type, part.value]));
        const today = parts.year + "-" + parts.month + "-" + parts.day;
        nowLine.hidden = date !== today;
        if (!nowLine.hidden) nowLine.style.top = (Number(parts.hour) * 60 + Number(parts.minute)) * 1.2 + "px";
    }
    arrange();
    tick();
    if (clock || nowLine) setInterval(tick, 30000);

    document.querySelectorAll(".slot-add").forEach(button => button.addEventListener("click", () => {
        const hour = Number(button.dataset.hour);
        const start = document.getElementById("startTime"), end = document.getElementById("endTime");
        const activityDate = document.getElementById("activityDate");
        if (!start || !end || !Number.isInteger(hour) || hour < 0 || hour > 23) return;
        start.value = String(hour).padStart(2, "0") + ":00";
        end.value = hour === 23 ? "23:59" : String(hour + 1).padStart(2, "0") + ":00";
        start.dispatchEvent(new Event("change", { bubbles: true }));
        end.dispatchEvent(new Event("change", { bubbles: true }));
        if (activityDate && date) activityDate.value = date;
        document.getElementById("newActivity")?.scrollIntoView({ behavior: "smooth" });
        document.querySelector('[name="title"]')?.focus();
    }));
    const allDay = document.getElementById("allDay");
    allDay?.addEventListener("change", () => {
        const fields = document.querySelector(".timed-fields");
        if (fields) fields.hidden = allDay.checked;
    });
    const recurrence = document.getElementById("recurrence");
    const days = document.querySelector(".weekday-picker");
    function showDays() { if (days) days.hidden = recurrence?.value !== "CUSTOM"; }
    recurrence?.addEventListener("change", showDays);
    showDays();
})();
