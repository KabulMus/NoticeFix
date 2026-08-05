package com.ethan.noticefix.utils;

import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import androidx.annotation.RequiresApi;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.graphics.drawable.IconCompat;

import com.ethan.noticefix.R;
import com.ethan.noticefix.activity.MainActivity;

/**
 * Author：SkySmile
 * Date：2019/2/28
 * Description：App的通知渠道配置
 */
//@TargetApi(Build.VERSION_CODES.S)
@SuppressWarnings("unused")
public class AppNotification {
    //通知ID
    //对于通知来说ID相同即为同一条通知，如果通知ID已存在，则更新通知内容，否则发送一条新的通知
    //这里为了每次都能发送一条新的通知，对ID进行累加
    private static int id = 1;

    //图标预览通知固定ID: 再次预览时先取消旧的再发新的, 避免通知堆积
    public final static int iconPreviewNoticeId = 19960325;

    //影视类通知渠道
    public final static String mediaChannelId = "chat"; //通知渠道ID
    //通知渠道名称，显示在手机上该APP的通知管理中，通过资源国际化
    public final static int mediaChannelImportance = NotificationManager.IMPORTANCE_HIGH; //通知渠道重要性

    //美食类通知渠道
    public final static String foodChannelId = "0x2"; //通知渠道ID
    public final static int foodChannelImportance = NotificationManager.IMPORTANCE_DEFAULT; //通知渠道重要性

    /**
     * 创建通知渠道
     *
     * @param applicationContext  上下文
     * @param channelId           渠道ID
     * @param channelIdName       渠道名称，显示在手机上该APP的通知管理中
     * @param channelIdImportance 渠道重要程度
     */
    public static void createNotificationChannel(Context applicationContext, String channelId,
                                                 String channelIdName, int channelIdImportance) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager notificationManager = (NotificationManager) applicationContext.getSystemService(
                    Context.NOTIFICATION_SERVICE);
            NotificationChannel notificationChannel = new NotificationChannel(channelId, channelIdName,
                    channelIdImportance);
            notificationManager.createNotificationChannel(notificationChannel);
        }
    }

    /**
     * 发送通知，根据需要进行扩展
     *
     * @param context   上下文
     * @param channelId 渠道ID（必须对应已创建的渠道ID）
     * @param title     通知标题
     * @param text      通知内容
     * @param smallIcon 通知小图标（显示在状态栏中的）,必须设置
     * @param largeIcon 通知大图标（下拉状态栏可见，显示在通知栏中），
     *                  注意：这里的图片ID不能是mipmap文件夹下的，因为BitmapFactory.decodeResource方法只能
     *                  获取到 drawable, sound, and raw resources;
     * @param pi        点击通知打开的页面
     */
    public static void sendNotification(Context context, String channelId, String title,
                                        String text, int smallIcon, int largeIcon, PendingIntent pi) {
        Notification initNotice = initNotice(context, channelId, title,
                text, smallIcon, largeIcon, pi);
        NotificationManager notificationManager = (NotificationManager) context.getSystemService(
                Context.NOTIFICATION_SERVICE);
//        notificationManager.notify(id++, notification);
        notificationManager.notify(id++, initNotice);
    }


    public static void sendFlashNoticeMessage(Context context, String pkgName){
        // 发送特殊通知 告诉系统刷新所有通知
        Intent intent = new Intent(context, MainActivity.class);
        PendingIntent pi;
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            pi = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE);
        } else {
            pi = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_ONE_SHOT);
        }
        String contextString = pkgName == null ? "null" : pkgName;
        Notification notification = AppNotification.initNotice(context, AppNotification.mediaChannelId,
                "easy-reset", contextString, R.mipmap.head, R.mipmap.head, pi);
        NotificationManager notificationManager = (NotificationManager) context.getSystemService(
                Context.NOTIFICATION_SERVICE);
//        notificationManager.notify(id++, notification);
        notificationManager.notify(19960324, notification);

    }

    /**
     * 发送一条使用指定图标的通知, 用于图标更新后预览效果.
     * 小图标(smallIcon)显示在状态栏, 通过 setColor 着色显示配置的颜色.
     *
     * @param context  上下文
     * @param title    通知标题(一般用应用名)
     * @param text     通知内容
     * @param icon     要预览的自定义图标位图
     * @param colorHex 小图标着色颜色(带#前缀的hex), 可为空
     */
    public static void sendIconPreviewNotice(Context context, String title, String text, Bitmap icon, String colorHex) {
        // 判断渠道是否开启, 未开启则创建
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (!isNotificationChannelEnabled(context, mediaChannelId)) {
                createNotificationChannel(context, mediaChannelId,
                        context.getString(R.string.channel_chat), mediaChannelImportance);
            }
        }
        Intent intent = new Intent(context, MainActivity.class);
        PendingIntent pi;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            pi = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE);
        } else {
            pi = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_ONE_SHOT);
        }
        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, mediaChannelId);
        builder.setContentTitle(title);
        builder.setContentText(text);
        builder.setWhen(System.currentTimeMillis());
        builder.setSmallIcon(IconCompat.createWithBitmap(icon));
        // 小图标着色: 状态栏小图标默认是白色单色, 设置 color 后按配置颜色显示 (与 hook 逻辑一致)
        if (colorHex != null && !colorHex.isEmpty()) {
            try {
                builder.setColor(android.graphics.Color.parseColor(colorHex));
            } catch (Exception ignored) {}
        }
        builder.setContentIntent(pi);
        builder.setAutoCancel(true);
        NotificationManager notificationManager = (NotificationManager) context.getSystemService(
                Context.NOTIFICATION_SERVICE);
        // 先取消旧预览通知, 再发新的, 避免堆积
        notificationManager.cancel(iconPreviewNoticeId);
        notificationManager.notify(iconPreviewNoticeId, builder.build());
    }


    public static Notification initNotice( Context context, String channelId, String title,
                                           String text, int smallIcon, int largeIcon, PendingIntent pi ) {
        //判断通知是否开启
        /*if (!isNotificationEnabled(context)) {
            AlertDialog.Builder builder = new AlertDialog.Builder(context);
            builder.setTitle("提示");
            builder.setMessage("是否开启通知？");
            builder.setPositiveButton("确定", (dialogInterface, i) -> openNotification(context));
            builder.setNegativeButton("取消", null);
            builder.show();
        }*/
        //判断某个渠道的通知是否开启
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (!isNotificationChannelEnabled(context, channelId)) {
                // 渠道名称通过资源国际化, 跟随系统语言
                String message = "";
                if ( channelId.equals(mediaChannelId)) {
                    message = context.getString(R.string.channel_chat);
                }
                if ( channelId.equals(foodChannelId)) {
                    message = context.getString(R.string.channel_food);
                }
                // 创建通知渠道
                createNotificationChannel(context, channelId, message, NotificationManager.IMPORTANCE_HIGH );

                /*AlertDialog.Builder builder = new AlertDialog.Builder(context);
                builder.setTitle("提示");
                builder.setMessage("是否开启"+message+"通知？");
                builder.setPositiveButton("确定", (dialogInterface, i) -> openNotificationChannel(context, channelId));
                builder.setNegativeButton("取消", null);
                builder.show();*/
            }
        }
        //发送通知
        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, channelId);
        builder.setContentTitle(title);
        builder.setContentText(text);
        builder.setWhen(System.currentTimeMillis());
        builder.setSmallIcon(smallIcon);
        builder.setLargeIcon(BitmapFactory.decodeResource(context.getResources(), largeIcon));
        builder.setContentIntent(pi);
        builder.setAutoCancel(true);
        return builder.build();
    }


    /**
     * 判断App通知是否开启
     * 注意这个方法判断的是通知总开关，如果APP通知被关闭，则其下面的所有通知渠道也被关闭
     */
    public static Boolean isNotificationEnabled(Context context) {
        NotificationManagerCompat notificationManagerCompat = NotificationManagerCompat
                .from(context);
        return notificationManagerCompat.areNotificationsEnabled();
    }


    /**
     * 判断APP某个通知渠道的通知是否开启
     */
    @RequiresApi(Build.VERSION_CODES.O)
    public static Boolean isNotificationChannelEnabled(Context context, String channelId) {
        NotificationManager notificationManager = (NotificationManager) context.getSystemService(
                Context.NOTIFICATION_SERVICE);
        NotificationChannel channel = notificationManager.getNotificationChannel(channelId);
        return null != channel && channel.getImportance() != NotificationManager.IMPORTANCE_NONE;
    }

    /**
     * 打开通知设置页面
     */
    @SuppressLint("ObsoleteSdkInt")
    public static void openNotification(Context context) {
        String packageName = context.getPackageName();
        int uid = context.getApplicationInfo().uid;
        Intent intent = new Intent();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            intent.setAction(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
            intent.putExtra(Settings.EXTRA_APP_PACKAGE, packageName);
            intent.putExtra(Settings.EXTRA_CHANNEL_ID, uid);
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            intent.setAction("android.settings.APP_NOTIFICATION_SETTINGS");
            intent.putExtra("app_package", packageName);
            intent.putExtra("app_uid", uid);
        } else if (Build.VERSION.SDK_INT == Build.VERSION_CODES.KITKAT) {
            intent.setAction(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            intent.addCategory(Intent.CATEGORY_DEFAULT);
            intent.setData(Uri.parse("package:$packageName"));
        } else {
            intent.setAction(Settings.ACTION_SETTINGS);
        }
        context.startActivity(intent);
    }


    /**
     * 打开通知渠道设置页面
     */
    @RequiresApi(Build.VERSION_CODES.O)
    public static void openNotificationChannel(Context context, String channelId) {
        Intent intent = new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS);
        intent.putExtra(Settings.EXTRA_APP_PACKAGE, context.getPackageName());
        intent.putExtra(Settings.EXTRA_CHANNEL_ID, channelId);
        context.startActivity(intent);
    }
}