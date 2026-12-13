package com.laimengchao.sso.settings.module.notice.controller;

import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.common.ErrorCode;
import com.laimengchao.sso.common.PageResult;
import com.laimengchao.sso.common.R;
import com.laimengchao.sso.common.security.PermissionCodes;
import com.laimengchao.sso.settings.module.notice.dto.NoticeFeedQuery;
import com.laimengchao.sso.settings.module.notice.service.NoticeAttachmentService;
import com.laimengchao.sso.settings.module.notice.service.NoticeService;
import com.laimengchao.sso.settings.module.notice.vo.NoticeFeedVO;
import com.laimengchao.sso.settings.module.notice.vo.NoticeMessageVO;
import com.laimengchao.sso.common.security.SecurityUser;
import com.laimengchao.sso.common.security.SecurityUtils;
import lombok.Data;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/**
 * 我的待办/消息：统一账号中心右上角消息铃铛直接调用（登录即可，无按钮权限）。
 * 令牌由网关透传，账号ID 一律取自当前登录身份，前端传什么账号都不作数。
 */
@RestController
@RequestMapping("/api/settings/notices")
public class MeNoticeController {

    private final NoticeService noticeService;
    private final NoticeAttachmentService attachmentService;

    public MeNoticeController(NoticeService noticeService, NoticeAttachmentService attachmentService) {
        this.noticeService = noticeService;
        this.attachmentService = attachmentService;
    }

    @GetMapping("/my")
    public R<List<NoticeMessageVO>> my(@RequestParam(required = false) Integer kind,
                                       @RequestParam(required = false) Boolean unreadOnly,
                                       @RequestParam(required = false) Integer limit) {
        return R.ok(noticeService.myMessages(currentAccountId(), kind, unreadOnly, limit));
    }

    /** 服务端真分页：total 由后端统计，不再受 /my 的 limit 上限截断。 */
    @GetMapping("/my/page")
    public R<PageResult<NoticeMessageVO>> myPage(@RequestParam(required = false) Integer kind,
                                                 @RequestParam(required = false) Boolean unreadOnly,
                                                 @RequestParam(required = false) String ruleCode,
                                                 @RequestParam(required = false) String keyword,
                                                 @RequestParam(required = false, defaultValue = "1") long current,
                                                 @RequestParam(required = false, defaultValue = "20") long size) {
        return R.ok(noticeService.myMessagePage(currentAccountId(), kind, unreadOnly, ruleCode, keyword, current, size));
    }

    /**
     * 消息中心统一 feed 真分页：待办(kind=1)=站内待办 + 审批待我审批合并去重；
     * 消息(kind=2)=站内消息。四列筛选(主题/应用/业务编码/发起人)下推 SQL，
     * current/size/total 全由后端给出，不受 /my 的 100 条上限截断。
     */
    @GetMapping("/my/feed")
    public R<PageResult<NoticeFeedVO>> feed(@RequestParam(defaultValue = "1") Integer kind,
                                            @RequestParam(required = false) String subject,
                                            @RequestParam(required = false) String app,
                                            @RequestParam(required = false) String bizNo,
                                            @RequestParam(required = false) String applicant,
                                            @RequestParam(required = false, defaultValue = "1") long current,
                                            @RequestParam(required = false, defaultValue = "10") long size) {
        NoticeFeedQuery q = new NoticeFeedQuery();
        q.setKind(kind);
        q.setSubject(subject);
        q.setApp(app);
        q.setBizNo(bizNo);
        q.setApplicant(applicant);
        q.setCurrent(current);
        q.setSize(size);
        return R.ok(noticeService.feedPage(currentAccountId(), q));
    }

    /** 真实计数：全部/待处理/已完成/今日生成，按 ruleCode 过滤；供页签与统计卡片显示。 */
    @GetMapping("/my/stats")
    public R<Map<String, Long>> myStats(@RequestParam(required = false) String ruleCode) {
        return R.ok(noticeService.myMessageStats(currentAccountId(), ruleCode));
    }

    /** kind 不传=全部未读；1=待办未读 2=消息未读（控制台三个数字卡片按 kind 分别取） */
    @GetMapping("/my/unread-count")
    public R<Long> unreadCount(@RequestParam(required = false) Integer kind) {
        return R.ok(noticeService.unreadCount(currentAccountId(), kind));
    }

    @PostMapping("/my/read")
    public R<Integer> markRead(@RequestBody ReadRequest body) {
        return R.ok(noticeService.markRead(currentAccountId(), body.getIds()));
    }

    @PostMapping("/my/read-all")
    public R<Integer> markAllRead() {
        // 不走 settings 的 @Permit 切面：调用方是统一账号中心（app=sso-center），
        // 会被切面的应用域校验拒绝。这里手工校验同一个权限码，保证前后端口径一致。
        SecurityUser user = SecurityUtils.currentUser()
                .orElseThrow(() -> new BizException(ErrorCode.UNAUTHORIZED));
        if (!user.isSuperAdmin() && !user.getPermissions().contains(PermissionCodes.MESSAGES_MARK_ALL_READ)) {
            throw new BizException(ErrorCode.FORBIDDEN, "无权限：" + PermissionCodes.MESSAGES_MARK_ALL_READ);
        }
        return R.ok(noticeService.markAllRead(user.getAccountId()));
    }

    /**
     * 下载消息附件：账号ID 只取当前登录身份，Service 内再校验「该消息确实发给这个人」。
     */
    @GetMapping("/attachments/{id}/download")
    public ResponseEntity<byte[]> download(@PathVariable Long id,
                                           jakarta.servlet.http.HttpServletRequest request) {
        SecurityUser user = SecurityUtils.currentUser()
                .orElseThrow(() -> new BizException(ErrorCode.UNAUTHORIZED));
        String xff = request.getHeader("X-Forwarded-For");
        String clientIp = xff == null || xff.isBlank() ? request.getRemoteAddr() : xff.split(",")[0].trim();
        NoticeAttachmentService.AttachmentFile file = attachmentService.download(id, user.getAccountId(),
                user.getUsername(), String.valueOf(user.getAccountId()), clientIp);
        String name = file.getFileName() == null || file.getFileName().isBlank() ? "attachment" : file.getFileName();
        String encoded = URLEncoder.encode(name, StandardCharsets.UTF_8).replace("+", "%20");
        return ResponseEntity.ok()
                .contentType(file.getMime() == null || file.getMime().isBlank()
                        ? MediaType.APPLICATION_OCTET_STREAM : MediaType.parseMediaType(file.getMime()))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + encoded
                        + "\"; filename*=UTF-8''" + encoded)
                .body(file.getBytes());
    }

    private Long currentAccountId() {
        SecurityUser user = SecurityUtils.currentUser()
                .orElseThrow(() -> new BizException(ErrorCode.UNAUTHORIZED));
        return user.getAccountId();
    }

    @Data
    public static class ReadRequest {
        private List<Long> ids;
    }
}
