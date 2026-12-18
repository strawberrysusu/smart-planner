package com.planner.garden;

import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;

import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import com.planner.auth.LoginSession;
import com.planner.user.UserRepository;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.HttpServletRequest;
import tools.jackson.databind.ObjectMapper;

@RestController
@RequestMapping("/api/garden")
public class GardenController {
    private final UserRepository users;
    private final EntityManager em;
    private final ObjectMapper json;
    private final Clock clock;

    public GardenController(UserRepository users, EntityManager em, ObjectMapper json, Clock clock) {
        this.users = users;
        this.em = em;
        this.json = json;
        this.clock = clock;
    }

    record Day(LocalDate date, double load, int limit, int low, int high, String zone, int reward) {}
    public static class Month {
        public YearMonth month;
        public List<Day> days = new ArrayList<>();
        public int balanced, over, earned, legacyDays;
        public Map<String,String> look = new HashMap<>();
        public int[] milestones;
    }
    public static class Garden {
        public LocalDate next;
        public int low, high, dew;
        public List<String> owned;
        public Month current;
        public List<Month> shelf = new ArrayList<>();
    }
    record State(long revision, int limit, Garden garden) {}
    public static class Action {
        public String kind, item;
        public long revision;
        public int limit, low, high;
        public LocalDate from;
        public List<Double> loads;
        public Garden initial;
    }

    private static final Map<String,Integer> COST = Map.ofEntries(
            Map.entry("fern",0), Map.entry("lime",10), Map.entry("sea",15), Map.entry("rose",15),
            Map.entry("iris",20), Map.entry("sun",20), Map.entry("twine",0), Map.entry("bow",10),
            Map.entry("bell",15), Map.entry("shades",10), Map.entry("round",15), Map.entry("dish",0),
            Map.entry("wood",10), Map.entry("pot",20), Map.entry("mushroom",0), Map.entry("house",20),
            Map.entry("bee",10), Map.entry("cat",30));

    private static String slot(String id) {
        return switch (id) {
            case "twine","bow","bell" -> "knot";
            case "shades","round" -> "glasses";
            case "dish","pot","wood" -> "base";
            case "house","mushroom" -> "decor";
            case "bee","cat" -> "friend";
            default -> "color";
        };
    }

    private static void require(boolean valid) {
        if (!valid) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
    }

    private static int[] milestones(YearMonth month) {
        long w = month.atDay(1).datesUntil(month.plusMonths(1).atDay(1))
                .filter(d -> d.getDayOfWeek().getValue() <= 5).count();
        return new int[]{0, (int)((w+2)/3), (int)((2*w+2)/3)};
    }

    private static void validateRange(int low, int high, int limit) {
        require(limit >= 6 && limit <= 16 && low > 0 && low < high && high <= limit);
    }

    private static Day score(LocalDate date, Double load, int limit, int low, int high) {
        validateRange(low, high, limit);
        require(load != null && Double.isFinite(load) && load >= 0);
        String zone = load < low ? "under" : load > high ? "over" : "ideal";
        return new Day(date, load, limit, low, high, zone, load < low ? 0 : load > high ? 5 : 10);
    }

    // Validate the one-time browser import against its history, including pre-ledger monthly totals.
    private static void validateImport(Garden g, int limit, LocalDate today) {
        require(g != null && g.next != null && !g.next.isAfter(today.plusDays(1))
                && g.current != null && YearMonth.from(g.next).equals(g.current.month)
                && g.shelf != null && g.owned != null && g.dew >= 0);
        validateRange(g.low,g.high,limit);
        Set<String> owned = new HashSet<>(g.owned);
        require(!owned.contains(null) && owned.size() == g.owned.size() && COST.keySet().containsAll(owned)
                && owned.containsAll(List.of("fern","dish","twine","mushroom")));
        int earned = 0;
        LocalDate cursor = g.next;
        List<Month> months = new ArrayList<>(g.shelf);
        months.add(0,g.current);
        for (Month m : months) {
            require(m != null && m.month != null && m.days != null && m.look != null
                    && m.legacyDays >= 0 && m.legacyDays <= 31 && m.days.size() <= 31
                    && m.milestones != null && m.milestones.length == 3);
            for (var entry : m.look.entrySet()) {
                require(owned.contains(entry.getValue()) && slot(entry.getValue()).equals(entry.getKey()));
            }
            int hits = 0, over = 0;
            for (int i = m.days.size()-1; i >= 0; i--) {
                Day d = m.days.get(i);
                cursor = cursor.minusDays(1);
                require(d != null && m.month.equals(YearMonth.from(cursor))
                        && d.equals(score(cursor,d.load,d.limit,d.low,d.high)));
                if (d.reward == 10) hits++;
                if (d.reward == 5) over++;
            }
            cursor = cursor.minusDays(m.legacyDays);
            require(YearMonth.from(cursor).equals(m.month) && m.balanced >= hits
                    && m.balanced <= hits + m.legacyDays && over == m.over
                    && m.earned == m.balanced * 10 + over * 5);
            earned += m.earned;
        }
        require(earned == g.dew + owned.stream().mapToInt(COST::get).sum());
    }

    private State read(GardenAccount row) {
        return row == null ? new State(0,0,null)
                : new State(row.revision,row.dailyLimit,json.readValue(row.snapshot,Garden.class));
    }

    @GetMapping
    @Transactional(readOnly = true)
    public State get(HttpServletRequest request) {
        return read(em.find(GardenAccount.class, LoginSession.getUserId(request)));
    }

    @PostMapping
    @Transactional
    public State change(@RequestBody Action a, HttpServletRequest request) {
        Long id = LoginSession.getUserId(request);
        // Serialize first creation, settlement and spending on the same account lock.
        var user = users.findByIdForUpdate(id).orElseThrow();
        var row = em.find(GardenAccount.class,id);
        LocalDate today = LocalDate.now(clock.withZone(user.zone()));
        Garden g;
        if (row == null) {
            require("init".equals(a.kind));
            validateImport(a.initial,a.limit,today);
            g = a.initial;
            row = new GardenAccount(user);
            row.dailyLimit = a.limit;
        } else {
            if ("init".equals(a.kind)) return read(row);
            if (a.revision != row.revision) throw new ResponseStatusException(HttpStatus.CONFLICT);
            g = read(row).garden;
            require(a.kind != null);
            if (!"settle".equals(a.kind)) require(g.next.equals(today));
            switch (a.kind) {
                case "settle" -> {
                    require(g.next.equals(a.from) && a.loads != null && !a.loads.isEmpty() && a.loads.size() <= 31);
                    for (Double load : a.loads) {
                        require(g.next.isBefore(today));
                        Day d = score(g.next,load,row.dailyLimit,g.low,g.high);
                        Month m = g.current;
                        m.days.add(d);
                        if (d.reward == 10) m.balanced++;
                        if (d.reward == 5) m.over++;
                        m.earned += d.reward;
                        g.dew += d.reward;
                        g.next = g.next.plusDays(1);
                        if (g.next.getDayOfMonth() == 1) {
                            g.shelf.add(0,m);
                            g.current = new Month();
                            g.current.month = YearMonth.from(g.next);
                            g.current.milestones = milestones(g.current.month);
                            g.current.look.putAll(Map.of("color","fern","base","dish","knot","twine"));
                        }
                    }
                }
                case "settings" -> {
                    validateRange(a.low,a.high,a.limit);
                    g.low = a.low;
                    g.high = a.high;
                    row.dailyLimit = a.limit;
                }
                case "buy" -> {
                    require(a.item != null && COST.containsKey(a.item) && !g.owned.contains(a.item));
                    int cost = COST.get(a.item);
                    require(g.dew >= cost);
                    g.dew -= cost;
                    g.owned.add(a.item);
                }
                case "wear" -> {
                    require(a.item != null && g.owned.contains(a.item));
                    String slot = slot(a.item);
                    if (!slot.equals("color") && a.item.equals(g.current.look.get(slot))) g.current.look.remove(slot);
                    else g.current.look.put(slot,a.item);
                }
                default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
            }
        }
        row.snapshot = json.writeValueAsString(g);
        if (row.id == null) em.persist(row);
        return new State(++row.revision,row.dailyLimit,g);
    }
}
