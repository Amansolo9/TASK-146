package com.eaglepoint.campus.print;

import android.content.Context;

import com.eaglepoint.campus.data.db.AppDatabase;
import com.eaglepoint.campus.data.entity.PrinterDeviceEntity;

public final class DefaultPrinterFactory implements PrintQueueService.AdapterFactory {
    private final Context ctx;
    private final AppDatabase db;
    public DefaultPrinterFactory(Context ctx, AppDatabase db) { this.ctx = ctx.getApplicationContext(); this.db = db; }

    @Override public PrinterAdapter adapterFor(String printerId, String connectionType) {
        PrinterDeviceEntity dev = printerId == null ? null : db.printing().findPrinter(printerId);
        String addr = dev != null ? dev.deviceName : (printerId == null ? "" : printerId);
        if ("bluetooth".equals(connectionType)) return new BluetoothPrinterAdapter(addr);
        if ("usb".equals(connectionType)) return new UsbPrinterAdapter(ctx, addr);
        return null;
    }
}
