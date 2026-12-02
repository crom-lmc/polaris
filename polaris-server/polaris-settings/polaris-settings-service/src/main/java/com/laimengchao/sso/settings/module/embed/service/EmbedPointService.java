package com.laimengchao.sso.settings.module.embed.service;

import com.laimengchao.sso.settings.module.embed.dto.EmbedPointCreateRequest;
import com.laimengchao.sso.settings.module.embed.dto.EmbedPointResponse;
import com.laimengchao.sso.settings.module.embed.dto.EmbedPointPatchRequest;
import com.laimengchao.sso.settings.module.embed.vo.EmbedPointHistoryVO;
import com.laimengchao.sso.settings.module.embed.vo.EmbedPointVO;
import java.util.List;

public interface EmbedPointService {

    List<EmbedPointVO> list(String keyword);

    EmbedPointVO create(EmbedPointCreateRequest req);

    EmbedPointVO update(Long id, EmbedPointPatchRequest patch);

    List<EmbedPointHistoryVO> histories(Long pointId);

    /** 跨服务按 key 取值，不存在返回 null（调用方走自身兜底） */
    EmbedPointResponse getByCode(String code);

    List<EmbedPointResponse> listAll();
}
