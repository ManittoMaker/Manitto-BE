package manitto.backend.domain.match.service;

import static net.logstash.logback.argument.StructuredArguments.kv;

import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import manitto.backend.domain.group.entity.Group;
import manitto.backend.domain.group.repository.GroupTemplateRepository;
import manitto.backend.domain.group.service.GroupValidator;
import manitto.backend.domain.match.dto.mapper.MatchDtoMapper;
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
import manitto.backend.global.repository.GlobalMongoTemplateRepository;
import manitto.backend.global.util.IdempotencyKey;
import manitto.backend.global.util.StringProcessor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class MatchService {

    private final MatchRepository matchRepository;
    private final MatchTemplateRepository matchTemplateRepository;
    private final GlobalMongoTemplateRepository globalMongoTemplateRepository;
    private final GroupTemplateRepository groupTemplateRepository;

    private final MatchValidator matchValidator;
    private final GroupValidator groupValidator;
    private final MatchProcessor matchProcessor;

    public MatchGetResultRes getUserResult(String groupId, String name, MatchGetResultReq req) {
        MatchResult matchResult = matchTemplateRepository.findMatchResultByGroupIdAndGiverAndPassword(
                groupId, name, req.getPassword());

        return MatchDtoMapper.toMatchGetResultRes(matchResult.getReceiver());
    }

    public MatchAllResultRes matchStart(String groupId, MatchStartReq req) {
        return matchStart(groupId, req, null);
    }

    public MatchAllResultRes matchStart(String groupId, MatchStartReq req, String idempotencyKey) {
        IdempotencyKey.validate(idempotencyKey);
        List<String> names = StringProcessor.filterNotBlank(req.getNames());
        Optional<MatchAllResultRes> savedResult = findSavedResult(groupId, names, idempotencyKey);
        if (savedResult.isPresent()) {
            return savedResult.get();
        }

        groupValidator.validateExists(groupId);
        // 같은 키로 동시에 들어온 요청은 먼저 저장된 결과를 반환
        try {
            matchValidator.validateAlreadyExists(groupId);
        } catch (CustomException e) {
            return findSavedResultOrInProgress(groupId, names, idempotencyKey).orElseThrow(() -> e);
        }

        matchValidator.validateMinimumSize(names);
        matchValidator.validateDuplicateName(names);

        List<MatchResult> matchResults = matchProcessor.matching(names);
        Match match = Match.create(groupId, matchResults, idempotencyKey);
        try {
            globalMongoTemplateRepository.saveWithoutDuplicatedId(match, Match.class);
        } catch (DuplicateKeyException e) {
            return findSavedResultOrInProgress(groupId, names, idempotencyKey).orElseThrow(() -> e);
        }

        return MatchDtoMapper.toMatchAllResultRes(groupId, matchResults);
    }

    private Optional<MatchAllResultRes> findSavedResult(String groupId, List<String> names, String idempotencyKey) {
        if (idempotencyKey == null) {
            return Optional.empty();
        }
        return matchTemplateRepository.findCommittedByIdempotencyKey(idempotencyKey)
                .map(match -> {
                    if (!match.isSameRequest(groupId, names)) {
                        throw new CustomException(ErrorCode.IDEMPOTENCY_KEY_REUSED);
                    }
                    return MatchDtoMapper.toMatchAllResultRes(match.getGroupId(), match.getMatches());
                });
    }

    // 같은 키 문서가 과반 복제 전이면 첫 요청이 아직 끝나지 않았음을 응답
    private Optional<MatchAllResultRes> findSavedResultOrInProgress(String groupId, List<String> names,
                                                                    String idempotencyKey) {
        Optional<MatchAllResultRes> savedResult = findSavedResult(groupId, names, idempotencyKey);
        if (savedResult.isEmpty() && idempotencyKey != null && matchRepository.existsByIdempotencyKey(idempotencyKey)) {
            throw new CustomException(ErrorCode.IDEMPOTENCY_REQUEST_IN_PROGRESS);
        }
        return savedResult;
    }

    public MatchGetGroupResultRes getGroupResult(MatchGetGroupResultReq req) {
        Group group = findGroupByLeaderNameAndGroupNameAndPassword(req.getLeaderName(), req.getGroupName(),
                req.getPassword());
        Match match = matchTemplateRepository.findMatchByGroupId(group.getId());

        return MatchDtoMapper.toMatchGetGroupResultRes(group.getId(), match.getMatches());
    }

    private Group findGroupByLeaderNameAndGroupNameAndPassword(String leaderName, String groupName,
                                                              String password) {
        List<Group> groups = groupTemplateRepository.findGroupsByLeaderNameAndGroupName(leaderName, groupName);
        if (groups.isEmpty()) {
            throw new CustomException(ErrorCode.GROUP_NOT_FOUND);
        }

        List<Group> passwordMatchedGroups = groups.stream()
                .filter(group -> group.matchesPassword(password))
                .toList();

        if (passwordMatchedGroups.isEmpty()) {
            groups.forEach(group -> logGroupResultLookup(group, "password_mismatch"));
            throw new CustomException(ErrorCode.GROUP_PASSWORD_MISMATCH);
        }
        if (passwordMatchedGroups.size() > 1) {
            throw new CustomException(ErrorCode.GROUP_INTEGRITY_VIOLATION);
        }

        Group group = passwordMatchedGroups.get(0);
        logGroupResultLookup(group, "success");
        return group;
    }

    // 매칭 확인 화면 A/B 테스트 분석용. 키는 OpenTelemetry feature flag 시맨틱 컨벤션을 따름
    private void logGroupResultLookup(Group group, String result) {
        log.info("[GROUP RESULT LOOKUP] {}, {}, {}, {}",
                kv("result", result),
                kv("feature_flag.key", "match_modal"),
                kv("feature_flag.result.variant", group.getVariant()),
                kv("feature_flag.context.id", group.getId()));
    }
}
