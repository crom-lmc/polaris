package com.laimengchao.sso.common.enums;

import lombok.Getter;

/**
 * 权限类型：
 * - MENU：菜单/页面级（控制能否进入某页面）
 * - BUTTON：按钮/操作级（控制页面内某个按钮/接口是否可用）—— 即「按钮级权限」
 * - TAB：页签级（控制页面内某个 Tab 视图）
 * - CARD：卡片级（控制概览/报表内某张统计卡片）
 * TAB/CARD 仅用于权限树层级展示与授权勾选，与 BUTTON 一样按 code 做 @Permit 鉴权，
 * 且不参与菜单构建（buildMenus 只取 MENU），不影响侧栏。
 */
@Getter
public enum PermissionType {

    MENU(1, "菜单"),
    BUTTON(2, "按钮"),
    TAB(3, "Tab"),
    CARD(4, "卡片");

    private final int code;
    private final String desc;

    PermissionType(int code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public static PermissionType of(int code) {
        for (PermissionType t : values()) {
            if (t.code == code) {
                return t;
            }
        }
        return BUTTON;
    }

    /** 是否为本枚举支持的合法类型码（1菜单/2按钮/3Tab/4卡片） */
    public static boolean isValid(int code) {
        for (PermissionType t : values()) {
            if (t.code == code) {
                return true;
            }
        }
        return false;
    }
}
