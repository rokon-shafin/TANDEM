(function (root) {
    "use strict";
    function minutes(value) {
        const match = /^(\d{2}):(\d{2})(?::(\d{2})(?:\.\d+)?)?$/.exec(value || "");
        if (!match) return null;
        const hour = Number(match[1]), minute = Number(match[2]), second = Number(match[3] || 0);
        return hour < 24 && minute < 60 && second < 60 ? hour * 60 + minute + second / 60 : null;
    }
    function layout(entries) {
        const items = entries.map((entry, index) => {
            const start = minutes(entry.start), end = minutes(entry.end);
            if (start === null || end === null || end <= start) return null;
            const top = start * 1.2;
            const bottom = Math.min(1728, Math.max(end * 1.2, top + 54));
            return { key: entry.key, index, top, bottom };
        }).filter(Boolean).sort((a, b) => a.top - b.top || a.bottom - b.bottom || a.index - b.index);
        const result = [];
        let group = [], groupEnd = -1;
        function finish() {
            const ends = [];
            for (const item of group) {
                let lane = ends.findIndex(end => end <= item.top);
                if (lane < 0) lane = ends.length;
                ends[lane] = item.bottom;
                item.lane = lane;
            }
            for (const item of group) {
                result.push({ key: item.key, top: item.top, height: item.bottom - item.top,
                    lane: item.lane, laneCount: ends.length });
            }
            group = [];
            groupEnd = -1;
        }
        for (const item of items) {
            if (group.length && item.top >= groupEnd) finish();
            group.push(item);
            groupEnd = Math.max(groupEnd, item.bottom);
        }
        if (group.length) finish();
        return result;
    }
    const api = { minutes, layout };
    if (typeof module !== "undefined" && module.exports) module.exports = api;
    else root.TandemPlannerLayout = api;
})(globalThis);
