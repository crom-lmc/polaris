package com.laimengchao.sso.settings.module.approval.service;

import com.laimengchao.sso.file.client.api.FileApi;
import com.laimengchao.sso.file.client.dto.FileMeta;
import com.laimengchao.sso.file.client.dto.SignUrlRequest;
import com.laimengchao.sso.settings.module.approval.vo.ApprovalContextVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 审批详情里的附件签名：把表单快照的 file_ids 逗号串签成临时预览链接。
 * <p>
 * 口径与合同 / 财务附件一致（{@code ContractAttachments.signedUrls}）：业务表只存 file_id，
 * URL 一律由统一文件服务现签，有效期 15 分钟。签名失败只跳过该条并记日志，
 * MUST NOT 让附件问题拖垮审批详情打开。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ApprovalAttachmentSigner {

    private static final long SIGN_EXPIRE_SECONDS = 900L;

    private final FileApi fileApi;

    /**
     * 签一个字段的附件串。
     *
     * @param raw file_ids 逗号串（兼容 List 形态的快照值）
     * @return 链接列表，可能为空；顺序与 file_id 顺序一致
     */
    public List<ApprovalContextVO.AttachmentLink> sign(Object raw) {
        List<String> ids = split(raw);
        List<ApprovalContextVO.AttachmentLink> out = new ArrayList<>(ids.size());
        SignUrlRequest req = new SignUrlRequest();
        req.setPurpose("VIEW");
        req.setExpiresSeconds(SIGN_EXPIRE_SECONDS);
        for (String fileId : ids) {
            String name = "附件";
            try {
                var metaResp = fileApi.meta(fileId);
                if (metaResp != null && metaResp.ok() && metaResp.getData() != null) {
                    FileMeta meta = metaResp.getData();
                    if (StringUtils.hasText(meta.getOriginalName())) {
                        name = meta.getOriginalName();
                    }
                }
                var signResp = fileApi.sign(fileId, req);
                String url = signResp != null && signResp.ok() && signResp.getData() != null
                        ? signResp.getData().getUrl() : null;
                out.add(new ApprovalContextVO.AttachmentLink(fileId, name, url));
            } catch (Exception ex) {
                log.warn("审批附件签名失败：fileId={} {}", fileId, ex.getMessage());
                out.add(new ApprovalContextVO.AttachmentLink(fileId, name, null));
            }
        }
        return out;
    }

    /** 逗号串 / List / 数组 → file_id 列表，去空去重保序 */
    private static List<String> split(Object raw) {
        if (raw == null) {
            return List.of();
        }
        List<String> rawIds = new ArrayList<>();
        if (raw instanceof String s) {
            rawIds.addAll(Arrays.asList(s.split(",")));
        } else if (raw instanceof Iterable<?> it) {
            it.forEach(x -> rawIds.add(x == null ? "" : String.valueOf(x)));
        } else if (raw.getClass().isArray()) {
            Object[] arr = (Object[]) raw;
            rawIds.addAll(Arrays.stream(arr).map(x -> x == null ? "" : String.valueOf(x)).toList());
        }
        Map<String, Boolean> seen = new LinkedHashMap<>();
        for (String id : rawIds) {
            String v = id.trim();
            if (!v.isEmpty()) {
                seen.putIfAbsent(v, Boolean.TRUE);
            }
        }
        return new ArrayList<>(seen.keySet());
    }
}
