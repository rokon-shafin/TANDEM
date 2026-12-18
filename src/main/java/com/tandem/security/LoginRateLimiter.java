package com.tandem.security;

import org.springframework.stereotype.Component;
import java.time.*;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** In-memory throttle; forwarded addresses are intentionally not consulted here. */
@Component
public class LoginRateLimiter {
    private static final int MAX_FAILURES = 5, MAX_IP_FAILURES = 20, MAX_KEYS = 10_000;
    private static final Duration WINDOW = Duration.ofMinutes(15);
    private final Clock clock;
    private final LinkedHashMap<String, Entry> failures = new LinkedHashMap<>(128, .75f, true);
    public LoginRateLimiter() { this(Clock.systemUTC()); }
    LoginRateLimiter(Clock clock) { this.clock = clock; }
    public synchronized boolean isBlocked(String account, String ip) {
        pruneExpired(); return blocked(pair(account,ip),MAX_FAILURES) || blocked("ip:"+normalize(ip),MAX_IP_FAILURES);
    }
    public synchronized boolean failed(String account, String ip) {
        pruneExpired(); Instant now=clock.instant(); increment(pair(account,ip),now); increment("ip:"+normalize(ip),now);
        return isBlocked(account,ip);
    }
    public synchronized void succeeded(String account,String ip) { failures.remove(pair(account,ip)); }
    private static String pair(String a,String ip){return "pair:"+normalize(ip)+":"+normalize(a);}
    private boolean blocked(String key,int max){Entry e=failures.get(key);return e!=null&&e.count>=max;}
    private void increment(String key,Instant now){Entry e=failures.get(key);failures.put(key,e==null||!e.started.plus(WINDOW).isAfter(now)?new Entry(now,1):new Entry(e.started,e.count+1));while(failures.size()>MAX_KEYS)failures.remove(failures.keySet().iterator().next());}
    private void pruneExpired(){if(failures.size()<MAX_KEYS/2)return;Instant cutoff=clock.instant().minus(WINDOW);failures.entrySet().removeIf(e->!e.getValue().started.isAfter(cutoff));}
    private static String normalize(String s){return s==null?"":s.trim().toLowerCase(Locale.ROOT);}
    private record Entry(Instant started,int count){}
}
