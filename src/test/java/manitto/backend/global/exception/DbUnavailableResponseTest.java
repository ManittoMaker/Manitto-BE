package manitto.backend.global.exception;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mongodb.MongoException;
import com.mongodb.MongoNotPrimaryException;
import com.mongodb.ServerAddress;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import manitto.backend.config.mongo.EnableMongoTestServer;
import manitto.backend.domain.group.service.GroupService;
import org.bson.BsonDocument;
import org.bson.Document;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.mongodb.UncategorizedMongoDbException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@Tag("integration")
@SpringBootTest
@AutoConfigureMockMvc
@EnableMongoTestServer
class ExceptionAdviceTest {

    private static final String BODY = "{\"leaderName\":\"팽도리\",\"groupName\":\"동물\"}";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private GroupService groupService;

    @Test
    void handleDbUnavailableException_에러_Primary를_찾지_못하면_503을_반환한다() throws Exception {
        given(groupService.create(any(), any()))
                .willThrow(new DataAccessResourceFailureException("Timed out while waiting for a server"));

        createGroup()
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value(ErrorCode.DB_UNAVAILABLE.getErrorCode()));
    }

    @Test
    void handleUncategorizedMongoDbException_에러_Primary가_아니어서_실패하면_503을_반환한다() throws Exception {
        MongoNotPrimaryException notPrimary = new MongoNotPrimaryException(
                BsonDocument.parse("{ ok: 0, code: 10107, codeName: 'NotWritablePrimary' }"), new ServerAddress());
        given(groupService.create(any(), any()))
                .willThrow(new UncategorizedMongoDbException("not primary", notPrimary));

        createGroup()
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value(ErrorCode.DB_UNAVAILABLE.getErrorCode()));
    }

    @Test
    void handleUncategorizedMongoDbException_에러_그_외_MongoDB_예외는_500을_반환한다() throws Exception {
        given(groupService.create(any(), any()))
                .willThrow(new UncategorizedMongoDbException("unknown", new MongoException("unknown")));

        createGroup()
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value(ErrorCode.SERVER_UNTRACKED_ERROR.getErrorCode()));
    }

    @Test
    void 서버를_찾지_못한_MongoDB_예외는_DataAccessResourceFailureException으로_변환된다() {
        try (MongoClient client = MongoClients.create("mongodb://127.0.0.1:1/?serverSelectionTimeoutMS=100")) {
            MongoTemplate template = new MongoTemplate(client, "test");

            assertThatThrownBy(() -> template.findOne(new Query(), Document.class, "groups"))
                    .isInstanceOf(DataAccessResourceFailureException.class);
        }
    }

    private ResultActions createGroup() throws Exception {
        return mockMvc.perform(post("/api/groups")
                .contentType(MediaType.APPLICATION_JSON)
                .content(BODY));
    }
}
