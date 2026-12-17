package manitto.backend.domain.group.service;

import java.util.Optional;
import lombok.RequiredArgsConstructor;
import manitto.backend.domain.group.dto.mapper.GroupDtoMapper;
import manitto.backend.domain.group.dto.request.GroupCreateReq;
import manitto.backend.domain.group.dto.response.GroupCountRes;
import manitto.backend.domain.group.dto.response.GroupCreateRes;
import manitto.backend.domain.group.dto.response.GroupGetNameRes;
import manitto.backend.domain.group.entity.Group;
import manitto.backend.domain.group.repository.GroupCountTemplateRepository;
import manitto.backend.domain.group.repository.GroupRepository;
import manitto.backend.domain.group.repository.GroupTemplateRepository;
import manitto.backend.global.exception.CustomException;
import manitto.backend.global.exception.ErrorCode;
import manitto.backend.global.repository.GlobalMongoTemplateRepository;
import manitto.backend.global.util.IdempotencyKey;
import manitto.backend.global.util.PasswordProvider;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class GroupService {

    private final GroupValidator groupValidator;
    private final GroupRepository groupRepository;
    private final GroupTemplateRepository groupTemplateRepository;
    private final GroupCountIncrementer groupCountIncrementer;
    private final GroupCountTemplateRepository groupCountTemplateRepository;
    private final GlobalMongoTemplateRepository globalMongoTemplateRepository;
    private final GroupVariantAssigner groupVariantAssigner;

    public GroupCreateRes create(GroupCreateReq req) {
        return create(req, null);
    }

    public GroupCreateRes create(GroupCreateReq req, String idempotencyKey) {
        IdempotencyKey.validate(idempotencyKey);
        Optional<GroupCreateRes> savedResult = findSavedResult(req, idempotencyKey);
        if (savedResult.isPresent()) {
            return savedResult.get();
        }

        // 같은 키로 동시에 들어온 요청은 먼저 저장된 결과를 반환
        try {
            groupValidator.validateLeaderAndGroupUnique(req.getLeaderName(), req.getGroupName());
        } catch (CustomException e) {
            return findSavedResultOrInProgress(req, idempotencyKey).orElseThrow(() -> e);
        }

        Group group = Group.create(req.getLeaderName(), req.getGroupName(), PasswordProvider.generatePassword(),
                idempotencyKey, groupVariantAssigner.assign());
        try {
            globalMongoTemplateRepository.saveWithoutDuplicatedId(group, Group.class);
        } catch (DuplicateKeyException e) {
            return findSavedResultOrInProgress(req, idempotencyKey).orElseThrow(() -> e);
        }
        groupCountIncrementer.increment();

        return toGroupCreateRes(group);
    }

    private Optional<GroupCreateRes> findSavedResult(GroupCreateReq req, String idempotencyKey) {
        if (idempotencyKey == null) {
            return Optional.empty();
        }
        return groupTemplateRepository.findCommittedByIdempotencyKey(idempotencyKey)
                .map(group -> {
                    if (!group.isSameRequest(req.getLeaderName(), req.getGroupName())) {
                        throw new CustomException(ErrorCode.IDEMPOTENCY_KEY_REUSED);
                    }
                    return toGroupCreateRes(group);
                });
    }

    // 같은 키 문서가 과반 복제 전이면 첫 요청이 아직 끝나지 않았음을 응답
    private Optional<GroupCreateRes> findSavedResultOrInProgress(GroupCreateReq req, String idempotencyKey) {
        Optional<GroupCreateRes> savedResult = findSavedResult(req, idempotencyKey);
        if (savedResult.isEmpty() && idempotencyKey != null && groupRepository.existsByIdempotencyKey(idempotencyKey)) {
            throw new CustomException(ErrorCode.IDEMPOTENCY_REQUEST_IN_PROGRESS);
        }
        return savedResult;
    }

    private GroupCreateRes toGroupCreateRes(Group group) {
        return GroupDtoMapper.toGroupCreateRes(group.getId(), group.getLeaderName(), group.getGroupName(),
                group.getPassword(), group.getVariant());
    }

    public GroupCountRes count() {
        int count = groupCountTemplateRepository.getTotalGroups();
        return GroupDtoMapper.toGroupCountRes(count);
    }

    public GroupGetNameRes getGroupName(String groupId) {
        Group group = groupRepository.findById(groupId)
                .orElseThrow(() -> new CustomException(ErrorCode.GROUP_NOT_FOUND));
        return GroupDtoMapper.toGroupGetNameRes(group.getGroupName());
    }
}
