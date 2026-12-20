package com.ethan.noticefix.bean;

import com.google.gson.annotations.SerializedName;

public class CustomIconBean {
    @SerializedName(value = "packageName", alternate = {"pkgName"})
    public String pkgName;
    
    @SerializedName(value = "appName", alternate = {"label"})
    public String label;
    
    @SerializedName(value = "iconBitmap", alternate = {"iconBase64"})
    public String iconBase64;
    
    public String iconColor;
    
    // 隐藏逻辑字段，仅为兼容 Hook 核心
    public boolean noHandle = false;
    public boolean expandHeadsUp = false;
    public boolean expandStatusBar = false;
    /**
     * 关闭该应用的内置算法自动修复 (AUTO_FIX), 默认 false 即启用
     */
    public boolean noAutoFix = false;
}
