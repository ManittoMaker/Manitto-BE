package manitto.backend.global.exception;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mongodb.MongoException;
import com.mongodb.MongoQueryException;
import com.mongodb.ServerAddress;
import manitto.backend.config.mongo.EnableMongoTestServer;
import manitto.backend.domain.group.service.GroupService;
import org.bson.BsonDocument;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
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

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private GroupService groupService;

    @Test
    void handleMongoDbException_에러_재시도할_수_있는_DB_오류는_503을_반환한다() throws Exception {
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
