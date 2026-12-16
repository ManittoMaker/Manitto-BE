package manitto.backend.domain.match.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import manitto.backend.config.mongo.EnableMongoTestServer;
import manitto.backend.domain.group.dto.response.GroupGetNameRes;
import manitto.backend.domain.group.entity.Group;
import manitto.backend.domain.group.entity.GroupVariant;
import manitto.backend.domain.group.repository.GroupRepository;
import manitto.backend.domain.group.service.GroupService;
import manitto.backend.domain.match.dto.request.MatchGetGroupResultReq;
import manitto.backend.domain.match.dto.request.MatchGetResultReq;
import manitto.backend.domain.match.dto.request.MatchStartReq;
import manitto.backend.domain.match.dto.response.MatchAllResultRes;
import manitto.backend.domain.match.dto.response.MatchGetGroupResultRes;
import manitto.backend.domain.match.dto.response.MatchGetResultRes;
import manitto.backend.domain.match.entity.Match;
import manitto.backend.domain.match.entity.MatchResult;
import manitto.backend.domain.match.repository.MatchRepository;
import manitto.backend.domain.match.repository.MatchTemplateRepository;
import manitto.backend.global.exception.CustomException;
import manitto.backend.global.exception.ErrorCode;
import manitto.backend.testUtil.MatchDtoMother;
import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

@Tag("integration")
@SpringBootTest
@EnableMongoTestServer
@ExtendWith(OutputCaptureExtension.class)
class MatchServiceTest {

    private static final List<String> NAMES = List.of("name1", "name2", "name3");

    @Autowired
    private MatchService matchService;
    @Autowired
    private MatchRepository matchRepository;
    @Autowired
    private GroupRepository groupRepository;
    @Autowired
    private GroupService groupService;
    @Autowired
    private MongoTemplate mongoTemplate;
    @MockitoSpyBean
    private MatchValidator matchValidator;
    @MockitoSpyBean
    private MatchTemplateRepository matchTemplateRepository;

    @BeforeEach
    void setUp() {
        groupRepository.deleteAll();
        matchRepository.deleteAll();
    }

    @Test
    void getUserResult_정상_응답() {
        // given
        String groupId = "123abcABC";
        String giver = "giverName";
        String password = "password";
        MatchGetResultReq req = MatchDtoMother.createMatchGetResultReq(password);

        String receiver = "receiverName";
        MatchResult matchResult1 = MatchResult.create(giver, password, receiver);
        MatchResult matchResult2 = MatchResult.create(receiver, password, giver);
        Match match = Match.create(groupId, List.of(matchResult1, matchResult2));
        matchRepository.save(match);

        // when
        MatchGetResultRes result = matchService.getUserResult(groupId, giver, req);

        // then
        assertThat(result).isNotNull();
        assertThat(result.getReceiver()).isEqualTo(receiver);
    }

    @Test
    void matchStart_정상_응답_멤버가_2명() {
        // given
        String leaderName = "leader\n";
        String groupName = "\bgroup";
        String password = "password";

        String member1 = "name1";
        String member2 = "name2";
        MatchStartReq req = MatchDtoMother.createMatchStartReq(List.of(member1, member2));

        Group group = Group.create(leaderName, groupName, password);
        group = groupRepository.save(group);

        // when
        MatchAllResultRes result = matchService.matchStart(group.getId(), req);

        // then
        assertThat(group.getLeaderName()).isEqualTo("leader");
        assertThat(group.getGroupName()).isEqualTo("group");

        assertThat(result).isNotNull();
        assertThat(result.getGroupId()).isEqualTo(group.getId());
        assertThat(result.getResult())
                .extracting(MatchResult::getPassword)
                .doesNotContainNull();

        Map<String, String> matchMap = result.getResult().stream()
                .collect(Collectors.toMap(MatchResult::getGiver, MatchResult::getReceiver));
        assertThat(matchMap).containsEntry(member1, member2);
        assertThat(matchMap).containsEntry(member2, member1);
    }

    @Test
    void matchStart_에러_빈_문자열_포함_멤버가_2명() {
        // given
        String leaderName = "leader";
        String groupName = "group";
        String password = "password";

        String member1 = "name1";
        String member2 = "";
        MatchStartReq req = MatchDtoMother.createMatchStartReq(List.of(member1, member2));

        Group group = Group.create(leaderName, groupName, password);
        group = groupRepository.save(group);
        String groupId = group.getId();

        // when

        // then
        assertThatThrownBy(() -> matchService.matchStart(groupId, req))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.MATCH_MEMBER_SIZE_TOO_SMALL);
    }

    @Test
    void matchStart_에러_응답_멤버가_1명() {
        // given
        String leaderName = "leader";
        String groupName = "group";
        String password = "password";

        String member1 = "name1";
        MatchStartReq req = MatchDtoMother.createMatchStartReq(List.of(member1));

        Group group = Group.create(leaderName, groupName, password);
        group = groupRepository.save(group);
        String groupId = group.getId();

        // when

        // then
        assertThatThrownBy(() -> matchService.matchStart(groupId, req))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.MATCH_MEMBER_SIZE_TOO_SMALL);
    }

    @Test
    void matchStart_에러_이미_매칭된_그룹() {
        // given
        String leaderName = "leader";
        String groupName = "group";
        String password = "password";

        MatchStartReq req = MatchDtoMother.createMatchStartReq(List.of("name1", "name2"));

        Group group = Group.create(leaderName, groupName, password);
        group = groupRepository.save(group);
        String groupId = group.getId();
        matchService.matchStart(groupId, req);

        // when

        // then
        assertThatThrownBy(() -> matchService.matchStart(groupId, req))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.MATCH_ALREADY_EXIST);
    }

    @Test
    void getGroupResult_정상_응답() {
        // given
        String leaderName = "리더명";
        String groupName = "그룹명";
        String password = "그룹 비밀번호";
        Group group = Group.create(leaderName, groupName, password);
        group = groupRepository.save(group);

        List<MatchResult> matches = new ArrayList<>(List.of(
                MatchResult.create("멤버1", "멤버1 비밀번호", "멤버2"),
                MatchResult.create("멤버2", "멤버2 비밀번호", "멤버3"),
                MatchResult.create("멤버3", "멤버3 비밀번호", "멤버1")
        ));
        Match match = Match.create(group.getId(), matches);
        match = matchRepository.save(match);

        MatchGetGroupResultReq req = MatchDtoMother.createMatchGetGroupResultReq(leaderName, groupName, password);

        // when
        MatchGetGroupResultRes result = matchService.getGroupResult(req);

        // then
        assertThat(result.getResult()).isNotNull();

        List<MatchResult> matchesResult = result.getResult();

        for (int i = 0; i < matchesResult.size(); i++) {
            assertThat(matchesResult.get(i).getGiver()).isEqualTo(matches.get(i).getGiver());
            assertThat(matchesResult.get(i).getPassword()).isEqualTo(matches.get(i).getPassword());
            assertThat(matchesResult.get(i).getReceiver()).isEqualTo(matches.get(i).getReceiver());
        }
    }

    @Test
    void getGroupResult_정상_조회에_성공하면_그룹_ID와_variant를_로그로_남긴다(CapturedOutput output) {
        // given
        Group group = groupRepository.save(Group.create("리더명", "그룹명", "그룹 비밀번호", null, GroupVariant.B));
        matchRepository.save(Match.create(group.getId(), List.of(
                MatchResult.create("멤버1", "멤버1 비밀번호", "멤버2"),
                MatchResult.create("멤버2", "멤버2 비밀번호", "멤버1")
        )));

        // when
        matchService.getGroupResult(MatchDtoMother.createMatchGetGroupResultReq("리더명", "그룹명", "그룹 비밀번호"));

        // then
        assertThat(output.getOut()).contains("[GROUP RESULT LOOKUP]", "result=success",
                "feature_flag.key=match_modal", "feature_flag.result.variant=B",
                "feature_flag.context.id=" + group.getId());
    }

    @Test
    void getGroupResult_에러_비밀번호가_틀리면_그룹_ID와_variant를_로그로_남긴다(CapturedOutput output) {
        // given
        Group group = groupRepository.save(Group.create("리더명", "그룹명", "그룹 비밀번호", null, GroupVariant.B));
        MatchGetGroupResultReq req = MatchDtoMother.createMatchGetGroupResultReq("리더명", "그룹명", "틀린 비밀번호");

        // when, then
        assertThatThrownBy(() -> matchService.getGroupResult(req))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.GROUP_PASSWORD_MISMATCH);
        assertThat(output.getOut()).contains("[GROUP RESULT LOOKUP]", "result=password_mismatch",
                "feature_flag.key=match_modal", "feature_flag.result.variant=B",
                "feature_flag.context.id=" + group.getId());
    }

    @Test
    void getGroupResult_에러_variant가_없는_그룹도_비밀번호가_틀리면_비밀번호_불일치() {
        // given
        groupRepository.save(Group.create("리더명", "그룹명", "그룹 비밀번호"));
        MatchGetGroupResultReq req = MatchDtoMother.createMatchGetGroupResultReq("리더명", "그룹명", "틀린 비밀번호");

        // when, then
        assertThatThrownBy(() -> matchService.getGroupResult(req))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.GROUP_PASSWORD_MISMATCH);
    }

    @Test
    void getGroupName_정상_응답() {
        // given
        String leaderName = "리더명";
        String groupName = "그룹명";
        String password = "그룹 비밀번호";
        Group group = Group.create(leaderName, groupName, password);
        group = groupRepository.save(group);

        // when
        GroupGetNameRes result = groupService.getGroupName(group.getId());

        // then
        assertThat(result).isNotNull();
        assertThat(result.getGroupName()).isEqualTo(groupName);
    }

    @Test
    void getGroupName_에러_조회_실패() {
        // given
        String groupId = "notExistGroupId";

        // when

        // then
        assertThatThrownBy(() -> groupService.getGroupName(groupId))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.GROUP_NOT_FOUND);
    }

    @Test
    void matchStart_정상_같은_멱등_키로_재요청하면_처음_매칭_결과를_반환한다() {
        String groupId = saveGroup("group");
        // given
        String key = UUID.randomUUID().toString();
        MatchStartReq req = MatchDtoMother.createMatchStartReq(NAMES);
        MatchAllResultRes first = matchService.matchStart(groupId, req, key);

        // when
        MatchAllResultRes retried = matchService.matchStart(groupId, req, key);

        // then
        assertThat(retried.getResult())
                .extracting(MatchResult::getGiver, MatchResult::getReceiver, MatchResult::getPassword)
                .containsExactlyElementsOf(first.getResult().stream()
                        .map(r -> tuple(r.getGiver(), r.getReceiver(), r.getPassword()))
                        .toList());
        assertThat(matchRepository.count()).isEqualTo(1);
    }

    @Test
    void matchStart_에러_같은_멱등_키로_다른_멤버를_요청하면_거절한다() {
        String groupId = saveGroup("group");
        String key = UUID.randomUUID().toString();
        matchService.matchStart(groupId, MatchDtoMother.createMatchStartReq(NAMES), key);
        MatchStartReq otherReq = MatchDtoMother.createMatchStartReq(List.of("name1", "name2"));

        assertThatThrownBy(() -> matchService.matchStart(groupId, otherReq, key))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.IDEMPOTENCY_KEY_REUSED);
    }

    @Test
    void matchStart_에러_같은_멱등_키로_다른_그룹을_요청하면_거절한다() {
        String groupId = saveGroup("group");
        String key = UUID.randomUUID().toString();
        MatchStartReq req = MatchDtoMother.createMatchStartReq(NAMES);
        matchService.matchStart(groupId, req, key);
        String otherGroupId = saveGroup("otherGroup");

        assertThatThrownBy(() -> matchService.matchStart(otherGroupId, req, key))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.IDEMPOTENCY_KEY_REUSED);
    }

    @Test
    void matchStart_정상_멱등_키_없이_생성한_서로_다른_매칭은_키_인덱스에서_충돌하지_않는다() {
        String groupId = saveGroup("group");
        String otherGroupId = saveGroup("otherGroup");

        matchService.matchStart(groupId, MatchDtoMother.createMatchStartReq(NAMES), null);
        matchService.matchStart(otherGroupId, MatchDtoMother.createMatchStartReq(NAMES), null);

        assertThat(matchRepository.count()).isEqualTo(2);
        assertThat(mongoTemplate.getCollection("matches")
                .countDocuments(new Document("idempotencyKey", new Document("$exists", true))))
                .isZero();
    }

    @Test
    void matchStart_정상_검증_중에_같은_멱등_키의_매칭이_저장되면_저장된_매칭_결과를_반환한다() {
        // given
        String groupId = saveGroup("group");
        String key = UUID.randomUUID().toString();
        MatchStartReq req = MatchDtoMother.createMatchStartReq(List.of("name1", "name2"));
        Match saved = Match.create(groupId, List.of(
                MatchResult.create("name1", "password1", "name2"),
                MatchResult.create("name2", "password2", "name1")), key);
        doAnswer(invocation -> {
            matchRepository.save(saved);
            return invocation.callRealMethod();
        }).when(matchValidator).validateAlreadyExists(any());

        // when
        MatchAllResultRes result = matchService.matchStart(groupId, req, key);

        // then
        assertThat(result.getResult()).extracting(MatchResult::getPassword)
                .containsExactly("password1", "password2");
        assertThat(matchRepository.count()).isEqualTo(1);
    }

    @Test
    void matchStart_정상_저장_직전에_같은_멱등_키의_매칭이_저장되면_저장된_매칭_결과를_반환한다() {
        // given
        String groupId = saveGroup("group");
        String key = UUID.randomUUID().toString();
        MatchStartReq req = MatchDtoMother.createMatchStartReq(List.of("name1", "name2"));
        Match saved = Match.create(groupId, List.of(
                MatchResult.create("name1", "password1", "name2"),
                MatchResult.create("name2", "password2", "name1")), key);
        doAnswer(invocation -> {
            matchRepository.save(saved);
            return null;
        }).when(matchValidator).validateAlreadyExists(any());

        // when
        MatchAllResultRes result = matchService.matchStart(groupId, req, key);

        // then
        assertThat(result.getResult()).extracting(MatchResult::getPassword)
                .containsExactly("password1", "password2");
        assertThat(matchRepository.count()).isEqualTo(1);
    }

    @Test
    void matchStart_에러_같은_멱등_키의_매칭이_과반_복제_전이면_처리_중으로_거절한다() {
        // given
        String groupId = saveGroup("group");
        String key = UUID.randomUUID().toString();
        MatchStartReq req = MatchDtoMother.createMatchStartReq(List.of("name1", "name2"));
        matchRepository.save(Match.create(groupId, List.of(
                MatchResult.create("name1", "password1", "name2"),
                MatchResult.create("name2", "password2", "name1")), key));
        // 테스트 DB는 노드가 하나라 바로 과반 복제되므로, 과반 조회에서 보이지 않는 상태를 만듦
        doReturn(Optional.empty()).when(matchTemplateRepository).findCommittedByIdempotencyKey(key);

        // when, then
        assertThatThrownBy(() -> matchService.matchStart(groupId, req, key))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.IDEMPOTENCY_REQUEST_IN_PROGRESS);
        assertThat(matchRepository.count()).isEqualTo(1);
    }

    private String saveGroup(String groupName) {
        return groupRepository.save(Group.create("leader", groupName, "password")).getId();
    }
}
