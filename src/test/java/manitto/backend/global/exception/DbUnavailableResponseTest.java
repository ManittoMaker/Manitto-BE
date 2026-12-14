package manitto.backend.global.exception;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mongodb.MongoConnectionPoolClearedException;
import com.mongodb.MongoException;
import com.mongodb.MongoQueryException;
import com.mongodb.MongoServerUnavailableException;
import com.mongodb.MongoSocketReadException;
import com.mongodb.MongoTimeoutException;
import com.mongodb.ServerAddress;
import com.mongodb.connection.ClusterId;
import com.mongodb.connection.ServerId;
import java.util.stream.Stream;
import manitto.backend.config.mongo.EnableMongoTestServer;
import manitto.backend.domain.group.service.GroupService;
import org.bson.BsonDocument;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.mongodb.UncategorizedMongoDbException;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@Tag("integration")
@SpringBootTest
@AutoConfigureMockMvc
@EnableMongoTestServer
class DbUnavailableResponseTest {

    private static final String BODY = "{\"leaderName\":\"팽도리\",\"groupName\":\"동물\"}";
    private static final ServerAddress SERVER = new ServerAddress();

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private GroupService groupService;

    @ParameterizedTest(name = "{0}")
    @MethodSource("clientSideErrors")
    void handleMongoDbException_에러_서버에_닿기_전에_실패한_DB_오류는_503을_반환한다(DataAccessException e) throws Exception {
        given(groupService.create(any(), any())).willThrow(e);

        createGroup()
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value(ErrorCode.DB_UNAVAILABLE.getErrorCode()));
    }

    static Stream<Arguments> clientSideErrors() {
        return Stream.of(
                Arguments.of(Named.of("Primary를 찾지 못함", new DataAccessResourceFailureException(
                        "no primary", new MongoTimeoutException("no primary")))),
                Arguments.of(Named.of("연결 끊김", new DataAccessResourceFailureException(
                        "socket", new MongoSocketReadException("reset", SERVER)))),
                Arguments.of(Named.of("연결 풀 비워짐", new UncategorizedMongoDbException(
                        "pool cleared", new MongoConnectionPoolClearedException(
                                new ServerId(new ClusterId(), SERVER), null)))),
                Arguments.of(Named.of("서버 사용 불가", new UncategorizedMongoDbException(
                        "unavailable", new MongoServerUnavailableException("closed"))))
        );
    }

    @Test
    void handleMongoDbException_에러_재시도할_수_있는_서버_오류_코드는_503을_반환한다() throws Exception {
        MongoQueryException notPrimary = new MongoQueryException(
                BsonDocument.parse("{ ok: 0, code: 13436, codeName: 'NotPrimaryOrSecondary' }"), new ServerAddress());
        given(groupService.create(any(), any()))
                .willThrow(new UncategorizedMongoDbException("not primary", notPrimary));

        createGroup()
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value(ErrorCode.DB_UNAVAILABLE.getErrorCode()));
    }

    @Test
    void handleMongoDbException_에러_재시도할_수_없는_DB_오류는_500을_반환한다() throws Exception {
        given(groupService.create(any(), any()))
                .willThrow(new UncategorizedMongoDbException("unknown", new MongoException("unknown")));

        createGroup()
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value(ErrorCode.SERVER_UNTRACKED_ERROR.getErrorCode()));
    }

    private ResultActions createGroup() throws Exception {
        return mockMvc.perform(post("/api/groups")
                .contentType(MediaType.APPLICATION_JSON)
                .content(BODY));
    }
}
