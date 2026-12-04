package ui;

import exception.DataFileException;
import exception.NotFoundException;
import exception.StudyHubException;
import io.FileManager;
import model.FocusSeat;
import model.Member;
import model.NormalSeat;
import model.Reservation;
import model.ReservationStatus;
import model.Seat;
import model.StudyRoom;
import service.MemberService;
import service.ReservationService;
import service.SeatService;
import service.StatisticsService;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Scanner;
import java.util.Set;

/**
 * 콘솔 화면 입출력만 담당한다. 실제 처리는 서비스 클래스에 맡기고,
 * 서비스에서 던진 예외를 여기서 잡아 사용자에게 메시지로 보여준다.
 */
public class ConsoleMenu {
    private final MemberService memberService;
    private final SeatService seatService;
    private final ReservationService reservationService;
    private final FileManager fileManager;
    private final StatisticsService statisticsService;
    private final InputHelper input;

    public ConsoleMenu(MemberService memberService, SeatService seatService,
                       ReservationService reservationService, FileManager fileManager, Scanner scanner) {
        this.memberService = memberService;
        this.seatService = seatService;
        this.reservationService = reservationService;
        this.fileManager = fileManager;
        this.statisticsService = new StatisticsService(reservationService, seatService);
        this.input = new InputHelper(scanner);
    }

    /** 프로그램 메인 루프 */
    public void run() {
        while (true) {
            System.out.println("\n===== StudyHub 좌석 예약 관리 =====");
            System.out.println(" 1. 회원 관리");
            System.out.println(" 2. 좌석 조회");
            System.out.println(" 3. 예약 관리");
            System.out.println(" 4. 입실 / 퇴실");
            System.out.println(" 5. 운영 통계");
            System.out.println(" 0. 종료");
            int choice = input.readMenu("메뉴 선택 > ", 0, 5);
            switch (choice) {
                case 1 -> memberMenu();
                case 2 -> seatMenu();
                case 3 -> reservationMenu();
                case 4 -> checkInOutMenu();
                case 5 -> statisticsMenu();
                case 0 -> {
                    save();
                    System.out.println("데이터를 저장하고 프로그램을 종료합니다.");
                    return;
                }
            }
        }
    }

    /**
     * 하위 메뉴 동작을 실행하고, 발생한 예외를 오류 메시지로 출력한다.
     * 정상적으로 끝나면 바로 파일에 저장해서, 프로그램이 갑자기 꺼져도 데이터가 남게 한다.
     */
    private void runSafely(Runnable action) {
        try {
            processNoShows();
            action.run();
            save();
        } catch (InputCancelledException e) {
            // 모든 항목을 입력하기 전에는 데이터를 바꾸지 않으므로, 저장할 것도 없다.
            System.out.println("  - " + e.getMessage());
        } catch (IllegalArgumentException | IllegalStateException | StudyHubException e) {
            System.out.println("  ! 오류: " + e.getMessage());
        }
    }

    /** 시간이 지난 미입실 예약을 노쇼로 바꾸고, 있으면 알려준다. */
    private void processNoShows() {
        List<Reservation> noShows = reservationService.processNoShows();
        if (!noShows.isEmpty()) {
            System.out.println("  - 노쇼 처리(입실하지 않고 예약 시간이 지남): " + noShows.size() + "건");
            noShows.forEach(r -> System.out.println("    " + r));
            save();
        }
    }

    /** 저장. 실패해도 프로그램은 계속 실행하고 경고만 보여준다. */
    public void save() {
        try {
            fileManager.saveAll(memberService, reservationService);
        } catch (DataFileException e) {
            System.out.println("  ! 저장 오류: " + e.getMessage() + " (데이터는 메모리에 남아 있습니다)");
        }
    }

    // ---------------- 회원 관리 ----------------

    private void memberMenu() {
        while (true) {
            System.out.println("\n--- 회원 관리 --- (입력 중 q: 취소)");
            System.out.println(" 1. 회원 등록");
            System.out.println(" 2. 전체 회원 조회");
            System.out.println(" 3. 이름으로 검색");
            System.out.println(" 4. 회원 정보 수정");
            System.out.println(" 5. 이용권 충전");
            System.out.println(" 6. 회원 삭제");
            System.out.println(" 0. 이전 메뉴");
            int choice = input.readMenu("메뉴 선택 > ", 0, 6);
            if (choice == 0) return;
            runSafely(() -> {
                switch (choice) {
                    case 1 -> registerMember();
                    case 2 -> listMembers();
                    case 3 -> searchMembers();
                    case 4 -> updateMember();
                    case 5 -> chargeMember();
                    case 6 -> deleteMember();
                }
            });
        }
    }

    private void registerMember() {
        String name = input.readValidated("이름 > ", Member::validateName);
        String phone = readNewPhone("전화번호 (예: 010-1234-5678) > ", null);
        int hours = input.readInt("충전할 이용권 시간(시간 단위, 0~100) > ", 0, 100);
        Member member = memberService.register(name, phone, hours * 60);
        System.out.println("등록 완료: " + member);
    }

    private void listMembers() {
        List<Member> list = memberService.findAll();
        if (list.isEmpty()) {
            System.out.println("등록된 회원이 없습니다.");
            return;
        }
        System.out.println("총 " + list.size() + "명");
        list.forEach(m -> System.out.println("  " + m));
    }

    private void searchMembers() {
        if (memberService.count() == 0) {
            System.out.println("등록된 회원이 없습니다.");
            return;
        }
        String keyword = input.readString("검색할 이름 > ");
        List<Member> result = memberService.searchByName(keyword);
        if (result.isEmpty()) {
            System.out.println("검색 결과가 없습니다.");
            return;
        }
        result.forEach(m -> System.out.println("  " + m));
    }

    /**
     * 전체 회원 목록을 보여주고 회원 번호를 입력받는다.
     * 회원이 없으면 안내 후 null을 반환하고, 없는 번호면 바로 다시 입력받는다.
     */
    private Member selectMember(String prompt) {
        List<Member> list = memberService.findAll();
        if (list.isEmpty()) {
            System.out.println("등록된 회원이 없습니다.");
            return null;
        }
        System.out.println("[전체 회원 목록]");
        list.forEach(m -> System.out.println("  " + m));
        while (true) {
            String id = input.readString(prompt + " (예: M001) > ").toUpperCase();
            try {
                return memberService.find(id);
            } catch (NotFoundException e) {
                System.out.println("  ! " + e.getMessage());
            }
        }
    }

    private void updateMember() {
        Member current = selectMember("수정할 회원 번호");
        if (current == null) return;
        System.out.println("현재 정보: " + current);
        String name = input.readValidated("새 이름 (엔터=" + current.getName() + " 유지) > ",
                current.getName(), Member::validateName);
        String phone = input.readValidated("새 전화번호 (엔터=" + current.getPhone() + " 유지) > ",
                current.getPhone(), p -> {
                    Member.validatePhone(p);
                    memberService.checkPhoneAvailable(p, current.getId());
                });
        memberService.update(current.getId(), name, phone);
        System.out.println("수정 완료: " + current);
    }

    private void chargeMember() {
        Member member = selectMember("충전할 회원 번호");
        if (member == null) return;
        System.out.printf("현재 잔여 시간: %d시간 %02d분%n",
                member.getRemainingMinutes() / 60, member.getRemainingMinutes() % 60);
        int hours = input.readInt("충전할 시간(시간 단위, 1~100) > ", 1, 100);
        memberService.charge(member.getId(), hours * 60);
        System.out.println("충전 완료: " + member);
    }

    private void deleteMember() {
        Member member = selectMember("삭제할 회원 번호");
        if (member == null) return;
        if (reservationService.hasActiveReservation(member.getId())) {
            throw new IllegalStateException("진행 중인 예약(예약·이용 중)이 있는 회원은 삭제할 수 없습니다. 먼저 예약을 취소하거나 퇴실 처리하세요.");
        }
        if (input.confirm("정말 삭제할까요? " + member)) {
            int removed = reservationService.removeByMember(member.getId());
            memberService.delete(member.getId());
            System.out.println("삭제 완료." + (removed > 0 ? " (지난 예약 기록 " + removed + "건도 함께 삭제)" : ""));
        } else {
            System.out.println("삭제를 취소했습니다.");
        }
    }

    /** 전화번호를 입력받는 즉시 형식과 중복을 검사한다. 오류면 같은 항목을 다시 입력받는다. */
    private String readNewPhone(String prompt, String excludeId) {
        return input.readValidated(prompt, phone -> {
            Member.validatePhone(phone);
            memberService.checkPhoneAvailable(phone, excludeId);
        });
    }

    // ---------------- 좌석 조회 ----------------

    private void seatMenu() {
        while (true) {
            System.out.println("\n--- 좌석 조회 --- (입력 중 q: 취소)");
            System.out.println(" 1. 전체 좌석 목록");
            System.out.println(" 2. 좌석 배치도 (지금)");
            System.out.println(" 3. 좌석 배치도 (날짜·시간 지정)");
            System.out.println(" 4. 좌석 번호로 상세 조회");
            System.out.println(" 0. 이전 메뉴");
            int choice = input.readMenu("메뉴 선택 > ", 0, 4);
            if (choice == 0) return;
            runSafely(() -> {
                switch (choice) {
                    case 1 -> listSeats();
                    case 2 -> showLayout(reservationService.now());
                    case 3 -> showLayoutAt();
                    case 4 -> showSeatDetail();
                }
            });
        }
    }

    private void listSeats() {
        System.out.println("총 " + seatService.count() + "석");
        for (Seat seat : seatService.findAll()) {
            System.out.println("  " + seat);
        }
    }

    private void showLayoutAt() {
        LocalDate today = reservationService.now().toLocalDate();
        LocalDate date = input.readDate("날짜 (yyyy-MM-dd, 엔터=오늘) > ", today, today);
        int hour = input.readInt("시각 (" + ReservationService.OPEN_HOUR + "~"
                + (ReservationService.CLOSE_HOUR - 1) + ") > ",
                ReservationService.OPEN_HOUR, ReservationService.CLOSE_HOUR - 1);
        showLayout(date.atTime(hour, 0));
    }

    /** 지정한 시각 기준 배치도. 사용(예약) 중인 좌석은 [XX]로 표시한다. */
    private void showLayout(LocalDateTime time) {
        Set<String> occupied = reservationService.occupiedSeatIds(time);
        System.out.printf("%n%s 기준 좌석 현황 (사용 중 %d석 / 전체 %d석, X 표시 = 사용 중)%n",
                time.toString().replace('T', ' ').substring(0, 16), occupied.size(), seatService.count());
        printRow("일반석 ", seatService.findByType(NormalSeat.class), occupied, 10);
        printRow("집중석 ", seatService.findByType(FocusSeat.class), occupied, 10);
        printRow("스터디룸", seatService.findByType(StudyRoom.class), occupied, 10);
    }

    private void printRow(String title, List<Seat> seats, Set<String> occupied, int perLine) {
        System.out.println("\n[" + title + "]");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < seats.size(); i++) {
            String id = seats.get(i).getId();
            String label = occupied.contains(id) ? "X".repeat(id.length()) : id;
            sb.append('[').append(label).append("] ");
            if ((i + 1) % perLine == 0) {
                sb.append('\n');
            }
        }
        System.out.println(sb.toString().stripTrailing());
    }

    private void showSeatDetail() {
        String id = input.readString("좌석 번호 (예: N01, F03, R1) > ");
        Seat seat = seatService.find(id);
        System.out.println(seat);
        System.out.println("[진행 중인 예약 (오늘 이후)]");
        printReservations(reservationService.findUpcomingBySeat(seat.getId()));
    }

    // ---------------- 예약 관리 ----------------

    private void reservationMenu() {
        while (true) {
            System.out.println("\n--- 예약 관리 --- (입력 중 q: 취소)");
            System.out.println(" 1. 예약하기");
            System.out.println(" 2. 전체 예약 조회");
            System.out.println(" 3. 회원별 예약 조회");
            System.out.println(" 4. 날짜별 예약 조회");
            System.out.println(" 5. 예약 변경");
            System.out.println(" 6. 예약 취소");
            System.out.println(" 0. 이전 메뉴");
            int choice = input.readMenu("메뉴 선택 > ", 0, 6);
            if (choice == 0) return;
            runSafely(() -> {
                switch (choice) {
                    case 1 -> createReservation();
                    case 2 -> printReservations(reservationService.findAll());
                    case 3 -> listByMember();
                    case 4 -> listByDate();
                    case 5 -> changeReservation();
                    case 6 -> cancelReservation();
                }
            });
        }
    }

    /** 예약 순서: 회원 -> 날짜 -> 시작 시각 -> (그 시각 배치도) -> 좌석 -> 이용 시간 */
    private void createReservation() {
        Member member = selectMember("회원 번호");
        if (member == null) return;

        LocalDate date = readReservationDate(null);
        int startHour = readStartHour(date);

        LocalDateTime start = date.atTime(startHour, 0);
        showLayout(start);
        Seat seat = readAvailableSeat(reservationService.occupiedSeatIds(start));
        System.out.println("  " + seat);
        int hours = readHours(seat, startHour);

        Reservation r = reservationService.reserve(member, seat, date, startHour, hours);
        System.out.println("예약 완료: " + r);
    }

    /** 좌석 번호 입력. 없는 좌석이거나 그 시각에 사용 중이면 바로 다시 입력받는다. */
    private Seat readAvailableSeat(Set<String> occupied) {
        while (true) {
            String id = input.readString("좌석 번호 (예: N01, F03, R1) > ");
            try {
                Seat seat = seatService.find(id);
                if (occupied.contains(seat.getId())) {
                    System.out.println("  ! 그 시각에 이미 사용 중인 좌석입니다. 다른 좌석을 선택해주세요.");
                    continue;
                }
                return seat;
            } catch (NotFoundException e) {
                System.out.println("  ! " + e.getMessage());
            }
        }
    }

    /** 예약 날짜 입력. 오늘 이전 날짜는 바로 다시 입력받는다. */
    private LocalDate readReservationDate(LocalDate defaultDate) {
        LocalDate today = reservationService.now().toLocalDate();
        String hint = defaultDate == null ? "엔터=오늘" : "엔터=" + defaultDate + " 유지";
        return input.readDate("날짜 (yyyy-MM-dd, " + hint + ") > ",
                defaultDate == null ? today : defaultDate, today);
    }

    /** 시작 시각 입력. 오늘이면 이미 지난 시각은 바로 다시 입력받는다. */
    private int readStartHour(LocalDate date) {
        LocalDateTime now = reservationService.now();
        while (true) {
            int hour = input.readInt("시작 시각 (" + ReservationService.OPEN_HOUR + "~"
                    + (ReservationService.CLOSE_HOUR - 1) + "시) > ",
                    ReservationService.OPEN_HOUR, ReservationService.CLOSE_HOUR - 1);
            if (date.equals(now.toLocalDate()) && hour <= now.getHour()) {
                System.out.println("  ! 이미 지난 시각입니다. " + (now.getHour() + 1) + "시 이후로 입력해주세요.");
                continue;
            }
            return hour;
        }
    }

    /** 이용 시간 입력. 좌석 최대 시간과 운영 종료 시각을 동시에 고려한 범위로 받는다. */
    private int readHours(Seat seat, int startHour) {
        int max = Math.min(seat.getMaxHours(), ReservationService.CLOSE_HOUR - startHour);
        return input.readInt("이용 시간 (1~" + max + "시간, " + seat.getType() + " 최대 "
                + seat.getMaxHours() + "시간) > ", 1, max);
    }

    private void listByMember() {
        Member member = selectMember("조회할 회원 번호");
        if (member == null) return;
        printReservations(reservationService.findByMember(member.getId()));
    }

    private void listByDate() {
        LocalDate today = reservationService.now().toLocalDate();
        LocalDate date = input.readDate("날짜 (yyyy-MM-dd, 엔터=오늘) > ", today, null);
        printReservations(reservationService.findByDate(date));
    }

    private void printReservations(List<Reservation> list) {
        if (list.isEmpty()) {
            System.out.println("예약 내역이 없습니다.");
            return;
        }
        System.out.println("총 " + list.size() + "건");
        list.forEach(r -> System.out.println("  " + r));
    }

    private void changeReservation() {
        Reservation r = selectReservation("변경할 수 있는 예약",
                reservationService.findByStatus(ReservationStatus.RESERVED), "변경할 예약 번호");
        if (r == null) return;
        System.out.println("현재 예약: " + r);

        String seatInput = input.readOptional("새 좌석 번호 (엔터=" + r.getSeat().getId() + " 유지) > ");
        Seat seat = seatInput.isEmpty() ? r.getSeat() : seatService.find(seatInput);
        LocalDate date = readReservationDate(r.getStart().toLocalDate());
        int startHour = readStartHour(date);
        int hours = readHours(seat, startHour);

        reservationService.change(r.getId(), seat, date, startHour, hours);
        System.out.println("변경 완료: " + r);
    }

    private void cancelReservation() {
        List<Reservation> all = reservationService.findAll();
        if (all.isEmpty()) {
            System.out.println("예약 내역이 없습니다.");
            return;
        }
        System.out.println("[전체 예약 목록]");
        printReservations(all);
        if (reservationService.findByStatus(ReservationStatus.RESERVED).isEmpty()) {
            System.out.println("취소할 수 있는 예약(예약 상태)이 없습니다.");
            return;
        }
        String id = input.readString("취소할 예약 번호 (예: B0001) > ");
        Reservation r = reservationService.find(id);
        if (r.getStatus() != ReservationStatus.RESERVED) {
            throw new IllegalStateException("취소할 수 없는 상태입니다: " + r.getStatus().getLabel());
        }
        if (input.confirm("이 예약을 취소할까요? " + r)) {
            reservationService.cancel(r.getId());
            System.out.println("취소 완료.");
        } else {
            System.out.println("취소하지 않았습니다.");
        }
    }

    // ---------------- 입실 / 퇴실 ----------------

    private void checkInOutMenu() {
        while (true) {
            System.out.println("\n--- 입실 / 퇴실 --- (입력 중 q: 취소)");
            System.out.println(" 1. 입실");
            System.out.println(" 2. 퇴실");
            System.out.println(" 3. 현재 이용 중인 목록");
            System.out.println(" 0. 이전 메뉴");
            int choice = input.readMenu("메뉴 선택 > ", 0, 3);
            if (choice == 0) return;
            runSafely(() -> {
                switch (choice) {
                    case 1 -> checkIn();
                    case 2 -> checkOut();
                    case 3 -> printReservations(reservationService.findByStatus(ReservationStatus.CHECKED_IN));
                }
            });
        }
    }

    /**
     * 예약 목록을 보여주고 그중에서 예약 번호를 고른다.
     * 목록이 비면 안내 후 null, 목록에 없는 번호면 바로 다시 입력받는다. 1건뿐이면 엔터로 선택할 수 있다.
     */
    private Reservation selectReservation(String title, List<Reservation> candidates, String prompt) {
        if (candidates.isEmpty()) {
            System.out.println(title + "이 없습니다.");
            return null;
        }
        System.out.println("[" + title + "]");
        candidates.forEach(r -> System.out.println("  " + r));
        String only = candidates.size() == 1 ? candidates.get(0).getId() : null;
        while (true) {
            String id = only == null
                    ? input.readString(prompt + " (예: B0001) > ")
                    : input.readOptional(prompt + " (엔터=" + only + ") > ");
            if (id.isEmpty()) id = only;
            for (Reservation r : candidates) {
                if (r.getId().equalsIgnoreCase(id)) return r;
            }
            System.out.println("  ! 목록에 있는 예약 번호를 입력해주세요.");
        }
    }

    /**
     * 입실: 지금 입실할 수 있는 예약만 고른다.
     * 1건이면 번호를 묻지 않고 바로 입실, 여러 건이면(앞뒤로 붙은 예약) 선택, 없으면 다음 예약을 안내한다.
     */
    private void checkIn() {
        Member member = selectMember("입실할 회원 번호");
        if (member == null) return;
        List<Reservation> available = reservationService.findCheckInAvailable(member.getId());
        if (available.isEmpty()) {
            System.out.println("지금 입실할 수 있는 예약이 없습니다. (예약 시작 "
                    + ReservationService.EARLY_CHECKIN_MINUTES + "분 전부터 입실 가능)");
            Reservation next = reservationService.findNextReservation(member.getId());
            if (next != null) {
                System.out.println("  다음 예약: " + next);
                System.out.println("  입실 가능 시각: " + next.getStart()
                        .minusMinutes(ReservationService.EARLY_CHECKIN_MINUTES).toString().replace('T', ' '));
            }
            return;
        }
        Reservation r = available.size() == 1
                ? available.get(0)
                : selectReservation(member.getName() + " 님의 입실 가능한 예약", available, "입실할 예약 번호");
        reservationService.checkIn(r.getId());
        System.out.println("입실 완료: " + r);
    }

    /** 퇴실: 회원의 이용 중인 예약은 보통 1건이므로 번호를 묻지 않고 바로 퇴실한다. */
    private void checkOut() {
        Member member = selectMember("퇴실할 회원 번호");
        if (member == null) return;
        List<Reservation> inUse = reservationService.findByMemberAndStatus(member.getId(), ReservationStatus.CHECKED_IN);
        if (inUse.isEmpty()) {
            System.out.println(member.getName() + " 님은 이용 중인 좌석이 없습니다.");
            return;
        }
        // 이용 중 예약이 2건 이상인 경우(이전 버전 데이터 등)에만 선택하게 한다.
        Reservation r = inUse.size() == 1
                ? inUse.get(0)
                : selectReservation(member.getName() + " 님의 이용 중인 예약", inUse, "퇴실할 예약 번호");
        int deducted = reservationService.checkOut(r.getId());
        System.out.println("퇴실 완료: " + r);
        System.out.printf("  이용권 %d분 차감%n", deducted);
        System.out.println("  " + member);
        if (deducted < r.getUsedMinutes()) {
            System.out.println("  ! 잔여 이용권이 부족해 " + (r.getUsedMinutes() - deducted) + "분은 차감하지 못했습니다. 충전이 필요합니다.");
        }
    }

    // ---------------- 운영 통계 ----------------

    private void statisticsMenu() {
        while (true) {
            System.out.println("\n--- 운영 통계 ---  (입력 중 q: 취소)");
            System.out.println(" 1. 좌석 이용률");
            System.out.println(" 2. 회원별 이용 시간 TOP 5");
            System.out.println(" 3. 시간대별 혼잡도");
            System.out.println(" 4. 예약 상태 요약 (취소율·노쇼율)");
            System.out.println(" 0. 이전 메뉴");
            int choice = input.readMenu("메뉴 선택 > ", 0, 4);
            if (choice == 0) return;
            runSafely(() -> {
                LocalDate[] period = readPeriod();
                if (period == null) return;
                switch (choice) {
                    case 1 -> showUtilization(period[0], period[1]);
                    case 2 -> showTopMembers(period[0], period[1]);
                    case 3 -> showHourly(period[0], period[1]);
                    case 4 -> showStatusSummary(period[0], period[1]);
                }
            });
        }
    }

    /** 통계 기간 입력. 엔터를 누르면 예약 데이터의 처음/마지막 날짜를 쓴다. 예약이 없으면 null */
    private LocalDate[] readPeriod() {
        LocalDate first = statisticsService.firstDate();
        LocalDate last = statisticsService.lastDate();
        if (first == null) {
            System.out.println("예약 데이터가 없어 통계를 낼 수 없습니다.");
            return null;
        }
        LocalDate from = input.readDate("시작 날짜 (엔터=" + first + ") > ", first, null);
        LocalDate to = input.readDate("끝 날짜 (엔터=" + last + ") > ", last, from);
        System.out.println("\n[기간: " + from + " ~ " + to + "]");
        return new LocalDate[]{from, to};
    }

    /** 값에 비례하는 막대(#) 문자열. max가 0이면 빈 막대 */
    private static String bar(double value, double max, int width) {
        int len = max <= 0 ? 0 : (int) Math.round(value / max * width);
        return "#".repeat(len);
    }

    private void showUtilization(LocalDate from, LocalDate to) {
        int operating = statisticsService.operatingHours(from, to);
        if (operating == 0) {
            System.out.println("기간 안에 예약 기록이 없습니다.");
            return;
        }
        System.out.println("좌석 1석당 운영 시간: " + operating + "시간 (예약 기록이 있는 "
                + statisticsService.activeDays(from, to) + "일 x 하루 "
                + (ReservationService.CLOSE_HOUR - ReservationService.OPEN_HOUR) + "시간)");

        System.out.println("\n[좌석 종류별 이용률]");
        for (Map.Entry<String, Double> e : statisticsService.utilizationByType(from, to).entrySet()) {
            System.out.printf("  %-5s %5.1f%% %s%n", e.getKey(), e.getValue(), bar(e.getValue(), 100, 30));
        }

        System.out.println("\n[이용률 상위 5석]");
        List<Map.Entry<Seat, Integer>> seats = new ArrayList<>(
                statisticsService.bookedHoursBySeat(from, to).entrySet());
        seats.sort(Map.Entry.<Seat, Integer>comparingByValue().reversed());
        for (int i = 0; i < Math.min(5, seats.size()); i++) {
            Map.Entry<Seat, Integer> e = seats.get(i);
            double rate = e.getValue() * 100.0 / operating;
            System.out.printf("  %d. %-4s %-5s %3d시간 (%5.1f%%) %s%n", i + 1, e.getKey().getId(),
                    e.getKey().getType(), e.getValue(), rate, bar(rate, 100, 30));
        }
    }

    private void showTopMembers(LocalDate from, LocalDate to) {
        List<Map.Entry<Member, Integer>> top = statisticsService.topMembersByUsage(from, to, 5);
        if (top.isEmpty()) {
            System.out.println("이용 완료된 예약이 없습니다.");
            return;
        }
        int max = top.get(0).getValue();
        System.out.println("[회원별 실제 이용 시간 TOP " + top.size() + "] (이용 완료 기준)");
        for (int i = 0; i < top.size(); i++) {
            Member m = top.get(i).getKey();
            int minutes = top.get(i).getValue();
            System.out.printf("  %d. %s(%s) %3d시간 %02d분 %s%n", i + 1, m.getName(), m.getId(),
                    minutes / 60, minutes % 60, bar(minutes, max, 25));
        }
    }

    private void showHourly(LocalDate from, LocalDate to) {
        int[] counts = statisticsService.hourlyOccupancy(from, to);
        int max = 0;
        int peak = ReservationService.OPEN_HOUR;
        for (int h = ReservationService.OPEN_HOUR; h < ReservationService.CLOSE_HOUR; h++) {
            if (counts[h] > max) {
                max = counts[h];
                peak = h;
            }
        }
        if (max == 0) {
            System.out.println("기간 안에 예약 기록이 없습니다.");
            return;
        }
        System.out.println("[시간대별 사용 좌석 수 합계] (취소·노쇼 제외)");
        for (int h = ReservationService.OPEN_HOUR; h < ReservationService.CLOSE_HOUR; h++) {
            System.out.printf("  %02d시 %3d %s%n", h, counts[h], bar(counts[h], max, 30));
        }
        if (max > 0) {
            System.out.printf("가장 붐비는 시간대: %02d시 ~ %02d시%n", peak, peak + 1);
        }
    }

    private void showStatusSummary(LocalDate from, LocalDate to) {
        Map<ReservationStatus, Integer> counts = statisticsService.countByStatus(from, to);
        int total = 0;
        for (int c : counts.values()) total += c;
        System.out.println("[예약 상태 요약] 총 " + total + "건");
        for (Map.Entry<ReservationStatus, Integer> e : counts.entrySet()) {
            double rate = total == 0 ? 0 : e.getValue() * 100.0 / total;
            System.out.printf("  %-6s %3d건 (%5.1f%%) %s%n", e.getKey().getLabel(), e.getValue(), rate, bar(rate, 100, 30));
        }
    }
}
