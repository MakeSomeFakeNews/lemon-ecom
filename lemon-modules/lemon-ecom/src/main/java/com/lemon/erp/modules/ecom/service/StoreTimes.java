package com.lemon.erp.modules.ecom.service;

import com.lemon.erp.modules.ecom.entity.EcomStore;
import org.springframework.util.StringUtils;

import java.time.DateTimeException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.zone.ZoneOffsetTransition;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/**
 * 店铺当地时间：订单时间按服务器时区保存（{@code order_time}），利润、销量统计按店铺时区归日、归月（{@code store_time}），
 * 与平台后台的口径一致；店铺没有设置时区时两者相同
 */
public final class StoreTimes {

    private StoreTimes() {
    }

    /** 店铺时区，没有设置或无法识别时为服务器时区 */
    public static ZoneId zone(EcomStore store) {
        if (store != null && StringUtils.hasText(store.getTimezone())) {
            try {
                return ZoneId.of(store.getTimezone().trim());
            } catch (DateTimeException ignored) {
                // 无法识别的时区按服务器时区
            }
        }
        return ZoneId.systemDefault();
    }

    /** 服务器时间换算为店铺当地时间 */
    public static LocalDateTime of(EcomStore store, LocalDateTime serverTime) {
        return serverTime == null ? null : serverTime.atZone(ZoneId.systemDefault()).withZoneSameInstant(zone(store)).toLocalDateTime();
    }

    /** 时差不变的一段服务器时间 [begin, end)：店铺时间 = 服务器时间 + seconds */
    public record Segment(LocalDateTime begin, LocalDateTime end, long seconds) {
    }

    /** 按两边的夏令时切换把 [begin, end) 分段（店铺修改时区后批量重算已有订单） */
    static List<Segment> segments(ZoneId server, ZoneId store, LocalDateTime begin, LocalDateTime end) {
        TreeSet<Instant> cuts = new TreeSet<>();
        Instant from = begin.atZone(server).toInstant();
        Instant to = end.atZone(server).toInstant();
        for (ZoneId z : List.of(server, store)) {
            ZoneOffsetTransition t = z.getRules().nextTransition(from);
            while (t != null && t.getInstant().isBefore(to)) {
                cuts.add(t.getInstant());
                t = z.getRules().nextTransition(t.getInstant());
            }
        }
        cuts.add(to);
        List<Segment> list = new ArrayList<>();
        Instant start = from;
        for (Instant cut : cuts) {
            LocalDateTime a = LocalDateTime.ofInstant(start, server);
            LocalDateTime b = LocalDateTime.ofInstant(cut, server);
            if (a.isBefore(b)) {
                list.add(new Segment(a, b, Duration.between(a, LocalDateTime.ofInstant(start, store)).getSeconds()));
            }
            start = cut;
        }
        return list;
    }
}
