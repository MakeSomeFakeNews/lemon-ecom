package com.lemon.erp.modules.ecom.cs.connector;

import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.common.i18n.Messages;
import com.lemon.erp.modules.ecom.connector.ConnectorContext;
import com.lemon.erp.modules.ecom.connector.ConnectorJson;
import com.lemon.erp.modules.ecom.connector.ConnectorSigns;
import com.lemon.erp.modules.ecom.connector.HttpJson;
import com.lemon.erp.modules.ecom.connector.WbApi;
import com.lemon.erp.modules.ecom.connector.WbApi.Host;
import com.lemon.erp.modules.ecom.connector.WbApi.Limit;
import com.lemon.erp.modules.ecom.connector.WbItems;
import com.lemon.erp.modules.ecom.connector.WbToken;
import com.lemon.erp.modules.ecom.cs.model.CsDirection;
import com.lemon.erp.modules.ecom.model.EcomPlatform;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Wildberries（野莓）客服：买家问题、买家聊天进买家消息，商品评价进评价管理。文档：https://dev.wildberries.cn/docs/openapi/customer-communication
 * <ul>
 *   <li>买家问题（商品页公开提问，令牌类别「评价与问题」）：GET /api/v1/questions（未回答的全部取，已回答的取提问时间在起点前 {@value #ANSWER_DAYS} 天内的）。
 *       一个问题一个会话，会话 ID 为 Q: + 问题 ID，提问与回答各一条消息。回复 PATCH /api/v1/questions（state = wbRu），平台审核后公开，
 *       60 天内只能再改一次</li>
 *   <li>买家聊天（令牌类别「买家聊天」）：GET /api/v1/seller/events（next 为毫秒时间戳，从起点开始翻到 totalEvents = 0），sender = client 为买家；
 *       商品卡片中的 rid 就是平台订单号。发送 POST /api/v1/seller/message，要用 /api/v1/seller/chats 返回的会话签名 replySign。只能由买家发起聊天</li>
 *   <li>令牌只有其中一种权限时只同步有权限的；沙箱没有买家聊天</li>
 *   <li>评价：GET /api/v1/feedbacks（同问题）+ /feedbacks/archive（没有文字和照片的评价直接进归档，按时间倒序取到起点为止），内容为评价文字、优点、缺点。
 *       回复 POST /api/v1/feedbacks/answer，已有回复时用 PATCH 修改；接口不校验评价 ID，先查询评价是否存在</li>
 * </ul>
 * 需要真实账号核对：聊天事件从指定时间开始时，更早建立的会话是否都会返回。
 */
@Component
public class WildberriesCsConnector implements MessageConnector {

    static final int ANSWER_DAYS = 30;
    private static final String QUESTION = "Q:";
    private static final String ANSWER = "A:";
    private static final int QUESTION_PAGE = 1000;
    private static final int QUESTION_MAX = 10_000;
    private static final int REVIEW_PAGE = 1000;
    private static final int CHAT_MESSAGE_MAX = 1000;
    private static final String API_SOURCE = "seller-public-api";
    private static final String PUBLISHED = "wbRu";

    @Override
    public EcomPlatform platform() {
        return EcomPlatform.WILDBERRIES;
    }

    @Override
    public Set<CsCapability> capabilities() {
        return EnumSet.of(CsCapability.MESSAGES, CsCapability.SEND_MESSAGE, CsCapability.REVIEWS, CsCapability.REVIEW_REPLY);
    }

    // ---------------------------------------------------------------- 问题与聊天

    @Override
    public List<ThreadDraft> fetchThreads(ConnectorContext ctx, LocalDateTime since) {
        WbApi api = WbApi.of(ctx);
        boolean questions = api.allowed(WbToken.Scope.FEEDBACKS);
        boolean chats = api.allowed(WbToken.Scope.CHAT) && !api.sandbox();
        if (!questions && !chats) {
            api.requireScopes(WbToken.Scope.FEEDBACKS, WbToken.Scope.CHAT);
        }
        List<ThreadDraft> out = new ArrayList<>();
        if (questions) {
            questions(api, false, null, out);
            questions(api, true, since.minusDays(ANSWER_DAYS), out);
        }
        if (chats) {
            out.addAll(chats(api, since));
        }
        return out;
    }

    private static void questions(WbApi api, boolean answered, LocalDateTime from, List<ThreadDraft> out) {
        for (int skip = 0; skip < QUESTION_MAX; skip += QUESTION_PAGE) {
            JsonNode list = api.get(Host.FEEDBACKS, "/api/v1/questions" + WbApi.query(WbApi.params("isAnswered", answered, "take", QUESTION_PAGE,
                    "skip", skip, "order", "dateDesc", "dateFrom", from == null ? null : ConnectorJson.toUnixSeconds(from))), Limit.FEEDBACKS)
                    .path("data").path("questions");
            for (JsonNode q : list) {
                out.add(question(q));
            }
            if (list.size() < QUESTION_PAGE) {
                return;
            }
        }
        ConnectorJson.warnPageLimit(WbApi.PLATFORM, "questions", QUESTION_MAX / QUESTION_PAGE);
    }

    private static ThreadDraft question(JsonNode q) {
        String id = ConnectorJson.str(q, "id");
        JsonNode product = q.path("productDetails");
        LocalDateTime asked = ConnectorJson.isoTime(ConnectorJson.str(q, "createdDate"));
        List<MessageDraft> messages = new ArrayList<>();
        messages.add(new MessageDraft(QUESTION + id, CsDirection.BUYER, "TEXT", ConnectorJson.str(q, "text"), List.of(), asked, null));
        String answer = ConnectorJson.str(q, "answer", "text");
        LocalDateTime answeredTime = ConnectorJson.isoTime(ConnectorJson.str(q, "answer", "createDate"));
        if (answer != null) {
            messages.add(new MessageDraft(answerId(id, answer), CsDirection.SELLER, "TEXT", answer, List.of(), answeredTime == null ? asked : answeredTime, null));
        }
        String subject = ConnectorJson.joinWith(" ", ConnectorJson.str(product, "supplierArticle"), ConnectorJson.str(product, "productName"));
        return new ThreadDraft(QUESTION + id, null, null, subject, answer == null ? null : 0, answeredTime == null ? asked : answeredTime, null, messages);
    }

    /** 回答没有自己的 ID，修改后也不留历史：按内容生成，发送时与之后同步回来的一致（不重复），修改后的回答是另一条 */
    private static String answerId(String questionId, String text) {
        return ANSWER + questionId + ":" + ConnectorSigns.sha256Hex(text.trim()).substring(0, 16);
    }

    private static List<ThreadDraft> chats(WbApi api, LocalDateTime since) {
        Map<String, ThreadDraft> threads = new LinkedHashMap<>();
        long next = ConnectorJson.toUnixSeconds(since) * 1000;
        for (int page = 0; page < CsConnectorSupport.MAX_PAGES; page++) {
            JsonNode result = api.get(Host.CHAT, "/api/v1/seller/events?next=" + next, Limit.CHAT).path("result");
            for (JsonNode e : result.path("events")) {
                MessageDraft m = message(e);
                String chat = ConnectorJson.str(e, "chatID");
                if (m == null || chat == null) {
                    continue;
                }
                ThreadDraft old = threads.get(chat);
                List<MessageDraft> messages = old == null ? new ArrayList<>() : old.messages();
                messages.add(m);
                threads.put(chat, new ThreadDraft(chat, null, ConnectorJson.firstNonBlank(ConnectorJson.str(e, "clientName"), old == null ? null : old.buyerName()),
                        null, null, m.sentTime(), m.platformOrderNo() != null ? m.platformOrderNo() : old == null ? null : old.platformOrderNo(), messages));
            }
            long following = result.path("next").asLong(0);
            if (result.path("totalEvents").asInt(0) == 0 || following <= next) {
                return new ArrayList<>(threads.values());
            }
            next = following;
        }
        ConnectorJson.warnPageLimit(WbApi.PLATFORM, "chat events", CsConnectorSupport.MAX_PAGES);
        return new ArrayList<>(threads.values());
    }

    /** 平台（wb）的系统消息、经接口发出的消息（发送时已记录，平台不给消息 ID，同步回来会重复）跳过 */
    private static MessageDraft message(JsonNode e) {
        String sender = ConnectorJson.str(e, "sender");
        if ("wb".equals(sender) || API_SOURCE.equals(ConnectorJson.str(e, "source"))) {
            return null;
        }
        JsonNode msg = e.path("message");
        JsonNode attachments = msg.path("attachments");
        List<String> files = new ArrayList<>();
        for (String kind : List.of("images", "files")) {
            for (JsonNode f : attachments.path(kind)) {
                String url = ConnectorJson.str(f, "url");
                if (url != null) {
                    files.add(url);
                }
            }
        }
        String text = ConnectorJson.str(msg, "text");
        String rid = ConnectorJson.str(attachments, "goodCard", "rid");
        if (text == null && files.isEmpty() && rid == null) {
            return null;
        }
        CsDirection direction = "client".equals(sender) ? CsDirection.BUYER : CsDirection.SELLER;
        return new MessageDraft(ConnectorJson.str(e, "eventID"), direction, text == null && !files.isEmpty() ? "FILE" : "TEXT", text, files,
                CsConnectorSupport.epoch(e.get("addTimestamp")), rid);
    }

    @Override
    public SentMessage sendMessage(ConnectorContext ctx, ThreadRef thread, String content) {
        WbApi api = WbApi.of(ctx);
        if (thread.conversationId().startsWith(QUESTION)) {
            String id = thread.conversationId().substring(QUESTION.length());
            api.patch(Host.FEEDBACKS, "/api/v1/questions", Limit.FEEDBACKS, Map.of("id", id, "answer", Map.of("text", content), "state", PUBLISHED));
            return new SentMessage(answerId(id, content), null);
        }
        if (content.length() > CHAT_MESSAGE_MAX) {
            throw new BizException("ecom.error.cs.wbMessageTooLong", CHAT_MESSAGE_MAX);
        }
        String sign = null;
        for (JsonNode c : api.get(Host.CHAT, "/api/v1/seller/chats", Limit.CHAT).path("result")) {
            if (thread.conversationId().equals(ConnectorJson.str(c, "chatID"))) {
                sign = ConnectorJson.str(c, "replySign");
            }
        }
        if (sign == null) {
            throw new BizException("ecom.error.cs.wbChatNotFound");
        }
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("replySign", sign);
        fields.put("message", content);
        JsonNode resp = api.postFields(Host.CHAT, "/api/v1/seller/message", Limit.CHAT, fields);
        if (!resp.path("errors").isEmpty()) {
            throw new BizException("ecom.error.connectorCallFailed", WbApi.PLATFORM, HttpJson.abbreviate(resp.path("errors").toString()));
        }
        return new SentMessage(null, CsConnectorSupport.epoch(resp.path("result").get("addTime")));
    }

    // ---------------------------------------------------------------- 评价

    @Override
    public List<ReviewDraft> fetchReviews(ConnectorContext ctx, LocalDateTime since) {
        WbApi api = WbApi.of(ctx);
        api.requireScopes(WbToken.Scope.FEEDBACKS);
        Map<String, ReviewDraft> out = new LinkedHashMap<>();
        reviews(api, "/api/v1/feedbacks/archive", WbApi.params(), since, out);
        LocalDateTime from = since.minusDays(ANSWER_DAYS);
        for (boolean answered : new boolean[]{true, false}) {
            reviews(api, "/api/v1/feedbacks", WbApi.params("isAnswered", answered, "dateFrom", ConnectorJson.toUnixSeconds(from)), from, out);
        }
        return new ArrayList<>(out.values());
    }

    /** 按时间倒序取到 from 为止 */
    private static void reviews(WbApi api, String path, Map<String, Object> filter, LocalDateTime from, Map<String, ReviewDraft> out) {
        for (int page = 0; page < CsConnectorSupport.MAX_PAGES; page++) {
            Map<String, Object> params = new LinkedHashMap<>(filter);
            params.put("take", REVIEW_PAGE);
            params.put("skip", page * REVIEW_PAGE);
            params.put("order", "dateDesc");
            JsonNode list = api.get(Host.FEEDBACKS, path + WbApi.query(params), Limit.FEEDBACKS).path("data").path("feedbacks");
            boolean older = false;
            for (JsonNode f : list) {
                ReviewDraft d = review(f);
                if (d.reviewTime() != null && d.reviewTime().isBefore(from)) {
                    older = true;
                } else if (d.rating() > 0) {
                    out.put(d.reviewId(), d);
                }
            }
            if (older || list.size() < REVIEW_PAGE) {
                return;
            }
        }
        ConnectorJson.warnPageLimit(WbApi.PLATFORM, path, CsConnectorSupport.MAX_PAGES);
    }

    private static ReviewDraft review(JsonNode f) {
        JsonNode product = f.path("productDetails");
        String pros = ConnectorJson.str(f, "pros");
        String cons = ConnectorJson.str(f, "cons");
        String content = ConnectorJson.joinWith("\n", ConnectorJson.str(f, "text"),
                pros == null ? null : Messages.get(Messages.DEFAULT_LOCALE, "ecom.text.cs.wbPros", pros),
                cons == null ? null : Messages.get(Messages.DEFAULT_LOCALE, "ecom.text.cs.wbCons", cons));
        return new ReviewDraft(ConnectorJson.str(f, "id"), ConnectorJson.str(product, "nmId"), null,
                WbItems.sku(ConnectorJson.str(product, "supplierArticle"), ConnectorJson.str(product, "size")), f.path("productValuation").asInt(0),
                ConnectorJson.str(product, "productName"), content, ConnectorJson.str(f, "userName"),
                ConnectorJson.isoTime(ConnectorJson.str(f, "createdDate")), null, ConnectorJson.str(f, "answer", "text"), null);
    }

    @Override
    public void replyReview(ConnectorContext ctx, String reviewId, String content) {
        WbApi api = WbApi.of(ctx);
        JsonNode review = api.get(Host.FEEDBACKS, "/api/v1/feedback" + WbApi.query(WbApi.params("id", reviewId)), Limit.FEEDBACKS).path("data");
        if (ConnectorJson.str(review, "id") == null) {
            throw new BizException("ecom.error.connectorCallFailed", WbApi.PLATFORM, "feedback " + reviewId + " not found");
        }
        Map<String, Object> body = Map.of("id", reviewId, "text", content);
        if (ConnectorJson.str(review, "answer", "text") == null) {
            api.post(Host.FEEDBACKS, "/api/v1/feedbacks/answer", Limit.FEEDBACKS, body);
        } else {
            api.patch(Host.FEEDBACKS, "/api/v1/feedbacks/answer", Limit.FEEDBACKS, body);
        }
    }
}
