package com.ethan.noticefix.dao;

import static com.ethan.noticefix.constant.MyConstant.CUSTOM_ICON_FILE;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.util.Log;

import com.google.gson.Gson;
import com.ethan.noticefix.R;
import com.ethan.noticefix.bean.AppInfo4View;
import com.ethan.noticefix.bean.CustomIconBean;
import com.ethan.noticefix.constant.MyConstant;
import com.ethan.noticefix.utils.AppNotification;
import com.ethan.noticefix.utils.ImageTools;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

import de.robv.android.xposed.XSharedPreferences;

public class CustomIconDao {

    public static final String FILE_NAME = CUSTOM_ICON_FILE;
    public static Gson gson = new Gson();
    public static Map<String, CustomIconBean> customIconBeanMap = new HashMap<>();

    public static boolean saveCustomIcon(Context context, String pkgName, Bitmap icon) {
        AppInfo4View app4ViewByPackageName = AppUtil.getApp4ViewByPackageName(context, pkgName);
        assert app4ViewByPackageName != null;
        app4ViewByPackageName.customIcon = icon;
        CustomIconBean oldBean = getCustomIcons(context, pkgName);
        if ( oldBean != null ) {
            oldBean.iconBase64 = ImageTools.bitmapToBase64(icon);
            return save(context, oldBean);
        }
        CustomIconBean customIconBean = new CustomIconBean();
        customIconBean.pkgName = pkgName;
        customIconBean.label = app4ViewByPackageName.AppName;
        customIconBean.iconBase64 = ImageTools.bitmapToBase64(icon);
        return save(context, customIconBean);
    }

    public static boolean save(Context context, CustomIconBean bean) {
        SharedPreferences sp = context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE);
        SharedPreferences.Editor edit = sp.edit();
        edit.putString(bean.pkgName, gson.toJson(bean));
        boolean commit = edit.commit();
        
        if (commit) {
            customIconBeanMap.put(bean.pkgName, bean);
            // 刷新所有通知, 让已发布的系统通知立即应用新图标
            AppNotification.sendFlashNoticeMessage(context, null);
            // 自动发出一条使用该图标的通知, 便于预览调试效果
            if (bean.iconBase64 != null && !bean.iconBase64.isEmpty()) {
                String title = bean.label != null && !bean.label.isEmpty() ? bean.label : bean.pkgName;
                AppNotification.sendIconPreviewNotice(context, title,
                        context.getString(R.string.icon_updated_preview),
                        ImageTools.base64ToBitmap(bean.iconBase64),
                        bean.iconColor);
            }
        }
        return commit;
    }

    public static boolean delete(Context context, String pkgName) {
        SharedPreferences sp = context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE);
        SharedPreferences.Editor edit = sp.edit();
        edit.remove(pkgName);
        boolean commit = edit.commit();
        
        if (commit) {
            customIconBeanMap.remove(pkgName);
            AppNotification.sendFlashNoticeMessage(context, null);
        }
        return commit;
    }

    public static CustomIconBean getCustomIcons(Context context, String pkgName) {
        return getAllCustomIcons(context).get(pkgName);
    }

    public static Map<String, CustomIconBean> getAllCustomIcons(Context context) {
        if (customIconBeanMap.isEmpty()) {
            SharedPreferences sp = context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE);
            Map<String, ?> all = sp.getAll();
            if (all != null) {
                all.forEach((k, v) -> {
                    try {
                        customIconBeanMap.put(k, gson.fromJson(v.toString(), CustomIconBean.class));
                    } catch (Exception ignored) {}
                });
            }
        }
        return customIconBeanMap;
    }
}