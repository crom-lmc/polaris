package com.laimengchao.sso.settings.module.sla.service;

import com.laimengchao.sso.settings.module.sla.dto.SlaThresholdRequest;
import com.laimengchao.sso.settings.module.sla.entity.SlaThreshold;
import com.laimengchao.sso.settings.module.sla.vo.SlaThresholdVO;

import java.util.List;

public interface SlaThresholdService {

    List<SlaThresholdVO> list(String keyword);

    SlaThresholdVO create(SlaThresholdRequest req);

    SlaThresholdVO update(Long id, SlaThresholdRequest req);

    void delete(Long id);

    /** 切换启用状态（列表内快捷启停），全局默认行不允许停用。 */
    SlaThresholdVO updateEnabled(Long id, Integer enabled);

    /** 跨服务读取：仅启用行，按 sort/id 排序，调用方自行按 事项→分类→全局 解析。 */
    List<SlaThreshold> internalEnabled();
}
