package service;

import exception.DuplicateException;
import exception.NotFoundException;
import model.Member;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 회원 등록·조회·수정·삭제를 담당한다. (HashMap으로 회원번호 -> 회원 관리) */
public class MemberService {
    private final Map<String, Member> members = new HashMap<>();

    /** 새 회원을 등록하고, 자동 부여된 회원 번호가 담긴 Member를 반환한다. */
    public Member register(String name, String phone, int remainingMinutes) {
        checkPhoneAvailable(phone, null);
        Member member = new Member(nextId(), name, phone, remainingMinutes);
        members.put(member.getId(), member);
        return member;
    }

    /** 파일에서 불러온 회원을 그대로 추가한다. (3단계 CSV 불러오기에서 사용) */
    public void add(Member member) {
        if (members.containsKey(member.getId())) {
            throw new DuplicateException("이미 존재하는 회원 번호입니다: " + member.getId());
        }
        members.put(member.getId(), member);
    }

    public Member find(String id) {
        Member member = members.get(id);
        if (member == null) {
            throw new NotFoundException("존재하지 않는 회원입니다: " + id);
        }
        return member;
    }

    public List<Member> findAll() {
        List<Member> list = new ArrayList<>(members.values());
        list.sort(Comparator.comparing(Member::getId));
        return list;
    }

    /** 이름에 검색어가 포함된 회원을 찾는다. */
    public List<Member> searchByName(String keyword) {
        List<Member> result = new ArrayList<>();
        for (Member m : findAll()) {
            if (m.getName().contains(keyword.trim())) {
                result.add(m);
            }
        }
        return result;
    }

    public void update(String id, String name, String phone) {
        Member member = find(id);
        checkPhoneAvailable(phone, id);
        member.setName(name);
        member.setPhone(phone);
    }

    /**
     * 다른 회원이 이미 쓰는 전화번호인지 검사한다. 중복이면 DuplicateException.
     * UI에서 번호를 입력받는 즉시 호출할 수 있도록 public으로 둔다.
     *
     * @param excludeId 검사에서 제외할 회원 번호 (정보 수정 시 본인 번호). 등록 시에는 null
     */
    public void checkPhoneAvailable(String phone, String excludeId) {
        Member other = findByPhone(phone);
        if (other != null && !other.getId().equals(excludeId)) {
            throw new DuplicateException("이미 사용 중인 전화번호입니다: " + phone);
        }
    }

    public void charge(String id, int minutes) {
        find(id).addMinutes(minutes);
    }

    public void delete(String id) {
        find(id); // 없으면 NotFoundException
        members.remove(id);
    }

    public int count() {
        return members.size();
    }

    /** 같은 형식으로 정리한 뒤 비교하므로 하이픈 유무와 상관없이 같은 번호를 찾는다. */
    private Member findByPhone(String phone) {
        String target = Member.normalizePhone(phone);
        for (Member m : members.values()) {
            if (m.getPhone().equals(target)) {
                return m;
            }
        }
        return null;
    }

    /** 현재 가장 큰 번호 + 1 로 새 회원번호를 만든다. (M001, M002, ...) */
    private String nextId() {
        int max = 0;
        for (String id : members.keySet()) {
            try {
                max = Math.max(max, Integer.parseInt(id.substring(1)));
            } catch (NumberFormatException | StringIndexOutOfBoundsException ignored) {
                // 형식이 다른 번호는 무시
            }
        }
        return String.format("M%03d", max + 1);
    }
}
