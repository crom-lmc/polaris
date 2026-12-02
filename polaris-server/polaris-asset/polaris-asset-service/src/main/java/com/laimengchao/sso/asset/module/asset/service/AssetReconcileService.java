package com.laimengchao.sso.asset.module.asset.service;

import com.laimengchao.sso.asset.module.asset.dto.AssetRequests.ReconcileRequest;
import com.laimengchao.sso.asset.module.asset.entity.AssetReconcile;
import com.laimengchao.sso.common.PageResult;

/** 资产账实核对。 */
public interface AssetReconcileService {

    PageResult<AssetReconcile> list(String keyword, long current, long size);

    AssetReconcile reconcile(ReconcileRequest request);
}
