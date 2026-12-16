package manitto.backend.domain.group.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import manitto.backend.config.mongo.EnableMongoTestServer;
import manitto.backend.domain.group.dto.request.GroupCreateReq;
import manitto.backend.domain.group.dto.response.GroupCountRes;
import manitto.backend.domain.group.dto.response.GroupCreateRes;
import manitto.backend.domain.group.entity.Group;
import manitto.backend.domain.group.entity.GroupVariant;
import manitto.backend.domain.group.repository.GroupCountTemplateRepository;
import manitto.backend.domain.group.repository.GroupRepository;
import manitto.backend.domain.group.repository.GroupTemplateRepository;
import manitto.backend.global.exception.CustomException;
import manitto.backend.global.exception.ErrorCode;
import manitto.backend.testUtil.GroupDtoMother;
import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

@Tag("integration")
@SpringBootTest
@EnableMongoTestServer
public class GroupServiceTest {

    @Autowired
    private GroupService groupService;
    @Autowired
    private GroupRepository groupRepository;
    @Autowired
    private GroupCountTemplateRepository groupCountTemplateRepository;
    @Autowired
    private MongoTemplate mongoTemplate;
    @MockitoSpyBean
    private GroupValidator groupValidator;
    @MockitoSpyBean
    private GroupTemplateRepository groupTemplateRepository;
    @MockitoSpyBean
    private GroupVariantAssigner groupVariantAssigner;

    @BeforeEach
    void setUp() {
        groupRepository.deleteAll();
    }

    @Test
    void create_정상_그룹을_생성하면_생성된_그룹_id가_반환된다() {
        //given
        String groupName = "포켓몬";
        String leaderName = "팽도리";
        GroupCreateReq req = GroupDtoMother.createGroupCreateReq(groupName, leaderName);

        // when
        GroupCreateRes result = groupService.create(req);

        // then
        assertThat(result).isNotNull();
        assertThat(result.getGroupId()).isNotBlank();

        Optional<Group> savedGroup = groupRepository.findById(result.getGroupId());
        assertThat(savedGroup).isPresent();
        assertThat(savedGroup.get().getGroupName()).isEqualTo("포켓몬");
        assertThat(savedGroup.get().getLeaderName()).isEqualTo("팽도리");
    }

    @Test
    void create_정상_그룹을_생성하면_groupCount가_비동기로_1_증가한다() {
        //given
        String groupName = "포켓몬";
        String leaderName = "팽도리";
        GroupCreateReq req = GroupDtoMother.createGroupCreateReq(groupName, leaderName);

        int beforeCreate = groupCountTemplateRepository.getTotalGroups();

        // when
        GroupCreateRes result = groupService.create(req);

        // then
        assertThat(result).isNotNull();
        assertThat(result.getGroupId()).isNotBlank();

        await().atMost(1, TimeUnit.SECONDS)
                .untilAsserted(() -> assertThat(groupCountTemplateRepository.getTotalGroups())
                        .isEqualTo(beforeCreate + 1));
    }

    @Test
    void create_실패_그룹_생성이_실패하면_groupCount가_증가하지_않는다() throws InterruptedException {
        // given: 첫 번째 그룹 생성 성공 및 비동기 카운트 증가 대기
        GroupCreateReq req = GroupDtoMother.createGroupCreateReq("포켓몬", "팽도리");
        int countBefore = groupCountTemplateRepository.getTotalGroups();

        groupService.create(req);
        await().atMost(1, TimeUnit.SECONDS)
                .untilAsserted(() -> assertThat(groupCountTemplateRepository.getTotalGroups())
                        .isEqualTo(countBefore + 1));

        int countBeforeFailure = groupCountTemplateRepository.getTotalGroups();

        // when: 동일한 리더 이름 + 그룹 이름으로 중복 생성 시도 → 예외 발생
        assertThatThrownBy(() -> groupService.create(req))
                .isInstanceOf(CustomException.class);

        // then: 비동기 작업이 실행될 여지(500ms)를 줘도 카운트가 변하지 않아야 함
        Thread.sleep(500);
        assertThat(groupCountTemplateRepository.getTotalGroups()).isEqualTo(countBeforeFailure);
    }

    @Test
    void count_정상응답() {
        // given

        // when
        GroupCountRes result = groupService.count();

        // then
        assertThat(result.getCount()).isInstanceOf(Integer.class);
    }

    @Test
    void create_정상_같은_멱등_키로_재요청하면_처음_결과를_반환하고_그룹은_하나만_저장한다() {
        // given
        String key = UUID.randomUUID().toString();
        GroupCreateReq req = GroupDtoMother.createGroupCreateReq("포켓몬", "팽도리");
        GroupCreateRes first = groupService.create(req, key);

        // when
        GroupCreateRes retried = groupService.create(req, key);

        // then
        assertThat(retried.getGroupId()).isEqualTo(first.getGroupId());
        assertThat(retried.getPassword()).isEqualTo(first.getPassword());
        assertThat(groupRepository.count()).isEqualTo(1);
    }

    @Test
    void create_정상_배정된_variant를_저장하고_응답한다() {
        // given
        doReturn(GroupVariant.B).when(groupVariantAssigner).assign();
        GroupCreateReq req = GroupDtoMother.createGroupCreateReq("포켓몬", "팽도리");

        // when
        GroupCreateRes result = groupService.create(req);

        // then
        assertThat(result.getVariant()).isEqualTo(GroupVariant.B);
        assertThat(groupRepository.findById(result.getGroupId()))
                .get()
                .extracting(Group::getVariant)
                .isEqualTo(GroupVariant.B);
    }

    @Test
    void create_정상_같은_멱등_키로_재요청하면_처음_배정된_variant를_반환한다() {
        // given
        String key = UUID.randomUUID().toString();
        GroupCreateReq req = GroupDtoMother.createGroupCreateReq("포켓몬", "팽도리");
        doReturn(GroupVariant.B, GroupVariant.A).when(groupVariantAssigner).assign();
        groupService.create(req, key);

        // when
        GroupCreateRes retried = groupService.create(req, key);

        // then
        assertThat(retried.getVariant()).isEqualTo(GroupVariant.B);
    }

    @Test
    void create_에러_같은_멱등_키로_다른_내용을_요청하면_거절한다() {
        // given
        String key = UUID.randomUUID().toString();
        groupService.create(GroupDtoMother.createGroupCreateReq("포켓몬", "팽도리"), key);
        GroupCreateReq otherReq = GroupDtoMother.createGroupCreateReq("동물", "고양이");

        // when, then
        assertThatThrownBy(() -> groupService.create(otherReq, key))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.IDEMPOTENCY_KEY_REUSED);
        assertThat(groupRepository.count()).isEqualTo(1);
    }

    @Test
    void create_정상_멱등_키_없이_생성한_서로_다른_그룹은_키_인덱스에서_충돌하지_않는다() {
        groupService.create(GroupDtoMother.createGroupCreateReq("포켓몬", "팽도리"), null);
        groupService.create(GroupDtoMother.createGroupCreateReq("동물", "고양이"), null);

        assertThat(groupRepository.count()).isEqualTo(2);
        assertThat(mongoTemplate.getCollection("groups")
                .countDocuments(new Document("idempotencyKey", new Document("$exists", true))))
                .isZero();
    }

    @Test
    void create_정상_검증_중에_같은_멱등_키의_그룹이_저장되면_저장된_그룹을_반환한다() {
        // given
        String key = UUID.randomUUID().toString();
        GroupCreateReq req = GroupDtoMother.createGroupCreateReq("포켓몬", "팽도리");
        Group saved = Group.create("팽도리", "포켓몬", "password", key);
        doAnswer(invocation -> {
            groupRepository.save(saved);
            return invocation.callRealMethod();
        }).when(groupValidator).validateLeaderAndGroupUnique(any(), any());

        // when
        GroupCreateRes result = groupService.create(req, key);

        // then
        assertThat(result.getGroupId()).isEqualTo(saved.getId());
        assertThat(groupRepository.count()).isEqualTo(1);
    }

    @Test
    void create_정상_저장_직전에_같은_멱등_키의_그룹이_저장되면_저장된_그룹을_반환한다() {
        // given
        String key = UUID.randomUUID().toString();
        GroupCreateReq req = GroupDtoMother.createGroupCreateReq("포켓몬", "팽도리");
        Group saved = Group.create("팽도리", "포켓몬", "password", key);
        doAnswer(invocation -> {
            groupRepository.save(saved);
            return null;
        }).when(groupValidator).validateLeaderAndGroupUnique(any(), any());

        // when
        GroupCreateRes result = groupService.create(req, key);

        // then
        assertThat(result.getGroupId()).isEqualTo(saved.getId());
        assertThat(groupRepository.count()).isEqualTo(1);
    }

    @Test
    void create_에러_같은_멱등_키의_그룹이_과반_복제_전이면_처리_중으로_거절한다() {
        // given
        String key = UUID.randomUUID().toString();
        GroupCreateReq req = GroupDtoMother.createGroupCreateReq("포켓몬", "팽도리");
        groupRepository.save(Group.create("팽도리", "포켓몬", "password", key));
        // 테스트 DB는 노드가 하나라 바로 과반 복제되므로, 과반 조회에서 보이지 않는 상태를 만듦
        doReturn(Optional.empty()).when(groupTemplateRepository).findCommittedByIdempotencyKey(key);

        // when, then
        assertThatThrownBy(() -> groupService.create(req, key))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.IDEMPOTENCY_REQUEST_IN_PROGRESS);
        assertThat(groupRepository.count()).isEqualTo(1);
    }
}
