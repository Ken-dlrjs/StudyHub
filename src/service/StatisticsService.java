package service;

import model.Member;
import model.Reservation;
import model.ReservationStatus;
import model.Seat;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 운영 통계를 계산한다. 계산 결과만 돌려주고, 화면 출력은 UI가 맡는다.
 * 기간은 예약 시작 날짜 기준으로 from ~ to (양 끝 포함)이다.
 */
public class StatisticsService {
    private final ReservationService reservationService;
    private final SeatService seatService;

    public StatisticsService(ReservationService reservationService, SeatService seatService) {
        this.reservationService = reservationService;
        this.seatService = seatService;
    }

    /** 예약 데이터의 첫 날짜. 예약이 없으면 null */
    public LocalDate firstDate() {
        List<Reservation> all = reservationService.findAll();
        return all.isEmpty() ? null : all.get(0).getStart().toLocalDate();
    }

    /** 예약 데이터의 마지막 날짜. 예약이 없으면 null */
    public LocalDate lastDate() {
        List<Reservation> all = reservationService.findAll();
        return all.isEmpty() ? null : all.get(all.size() - 1).getStart().toLocalDate();
    }

    /** 기간 안에 시작하는 예약 */
    private List<Reservation> inPeriod(LocalDate from, LocalDate to) {
        List<Reservation> result = new ArrayList<>();
        for (Reservation r : reservationService.findAll()) {
            LocalDate d = r.getStart().toLocalDate();
            if (!d.isBefore(from) && !d.isAfter(to)) {
                result.add(r);
            }
        }
        return result;
    }

    /** 좌석을 실제로 차지한 예약인가? (예약·이용 중·이용 완료. 취소와 노쇼는 제외) */
    private static boolean occupiedSeat(Reservation r) {
        ReservationStatus s = r.getStatus();
        return s == ReservationStatus.RESERVED || s == ReservationStatus.CHECKED_IN
                || s == ReservationStatus.COMPLETED;
    }

    /**
     * 기간 중 예약 기록이 하나라도 있는 날의 수. (HashSet으로 중복 날짜 제거)
     * 기록이 없는 날(휴무일, 데이터가 없는 날)까지 나누면 이용률이 실제보다 낮게 나오기 때문이다.
     */
    public int activeDays(LocalDate from, LocalDate to) {
        Set<LocalDate> days = new HashSet<>();
        for (Reservation r : inPeriod(from, to)) {
            days.add(r.getStart().toLocalDate());
        }
        return days.size();
    }

    /** 좌석 1석의 운영 시간 = 기록이 있는 날 수 x 하루 운영 시간 */
    public int operatingHours(LocalDate from, LocalDate to) {
        return activeDays(from, to) * (ReservationService.CLOSE_HOUR - ReservationService.OPEN_HOUR);
    }

    /** 좌석별 예약 시간 합계(시간). 좌석 순서(일반 -> 집중 -> 룸)를 유지한다. */
    public Map<Seat, Integer> bookedHoursBySeat(LocalDate from, LocalDate to) {
        Map<Seat, Integer> result = new LinkedHashMap<>();
        for (Seat seat : seatService.findAll()) {
            result.put(seat, 0);
        }
        for (Reservation r : inPeriod(from, to)) {
            if (occupiedSeat(r)) {
                result.merge(r.getSeat(), r.getHours(), Integer::sum);
            }
        }
        return result;
    }

    /** 좌석 종류별 이용률(%) = 예약 시간 합계 / (좌석 수 x 운영 시간) x 100 */
    public Map<String, Double> utilizationByType(LocalDate from, LocalDate to) {
        Map<String, Integer> hours = new LinkedHashMap<>();
        Map<String, Integer> seatCounts = new HashMap<>();
        for (Map.Entry<Seat, Integer> e : bookedHoursBySeat(from, to).entrySet()) {
            String type = e.getKey().getType();
            hours.merge(type, e.getValue(), Integer::sum);
            seatCounts.merge(type, 1, Integer::sum);
        }
        int operating = Math.max(1, operatingHours(from, to));
        Map<String, Double> result = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> e : hours.entrySet()) {
            result.put(e.getKey(), e.getValue() * 100.0 / (seatCounts.get(e.getKey()) * operating));
        }
        return result;
    }

    /** 회원별 실제 이용 시간(분) 상위 limit명. 이용 완료된 예약만 계산한다. */
    public List<Map.Entry<Member, Integer>> topMembersByUsage(LocalDate from, LocalDate to, int limit) {
        Map<Member, Integer> usage = new HashMap<>();
        for (Reservation r : inPeriod(from, to)) {
            if (r.getStatus() == ReservationStatus.COMPLETED) {
                usage.merge(r.getMember(), r.getUsedMinutes(), Integer::sum);
            }
        }
        List<Map.Entry<Member, Integer>> list = new ArrayList<>(usage.entrySet());
        // 이용 시간 내림차순, 같으면 회원 번호 오름차순
        list.sort(Map.Entry.<Member, Integer>comparingByValue().reversed()
                .thenComparing(e -> e.getKey().getId()));
        return list.subList(0, Math.min(limit, list.size()));
    }

    /** 시간대별 사용 좌석 수 합계. 배열 index = 시각(9~23), 값 = 그 1시간을 차지한 예약 수 */
    public int[] hourlyOccupancy(LocalDate from, LocalDate to) {
        int[] counts = new int[ReservationService.CLOSE_HOUR];
        for (Reservation r : inPeriod(from, to)) {
            if (!occupiedSeat(r)) continue;
            int startHour = r.getStart().getHour();
            for (int h = startHour; h < startHour + r.getHours() && h < counts.length; h++) {
                counts[h]++;
            }
        }
        return counts;
    }

    /** 상태별 예약 건수 (모든 상태를 0건부터 포함) */
    public Map<ReservationStatus, Integer> countByStatus(LocalDate from, LocalDate to) {
        Map<ReservationStatus, Integer> result = new EnumMap<>(ReservationStatus.class);
        for (ReservationStatus s : ReservationStatus.values()) {
            result.put(s, 0);
        }
        for (Reservation r : inPeriod(from, to)) {
            result.merge(r.getStatus(), 1, Integer::sum);
        }
        return result;
    }
}