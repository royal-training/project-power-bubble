package com.peng.powerbubble

import android.app.admin.DeviceAdminReceiver

/** 仅用于 lockNow() 兜底，以及作为设备所有者（device owner）的承载组件。 */
class PowerAdminReceiver : DeviceAdminReceiver()
