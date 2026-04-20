package com.eaglepoint.campus.print;

import android.content.Context;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbDeviceConnection;
import android.hardware.usb.UsbEndpoint;
import android.hardware.usb.UsbInterface;
import android.hardware.usb.UsbManager;

/** Local USB bulk-out printer adapter. */
public class UsbPrinterAdapter implements PrinterAdapter {
    private final Context ctx;
    private final String deviceName;

    public UsbPrinterAdapter(Context ctx, String deviceName) {
        this.ctx = ctx.getApplicationContext();
        this.deviceName = deviceName;
    }

    private UsbDevice find() {
        UsbManager m = (UsbManager) ctx.getSystemService(Context.USB_SERVICE);
        if (m == null) return null;
        for (UsbDevice d : m.getDeviceList().values()) {
            if (deviceName.equals(d.getDeviceName())) return d;
        }
        return null;
    }

    @Override public boolean isAvailable() { return find() != null; }

    @Override public boolean print(byte[] payload) throws Exception {
        UsbManager m = (UsbManager) ctx.getSystemService(Context.USB_SERVICE);
        UsbDevice dev = find();
        if (m == null || dev == null) throw new IllegalStateException("usb device not available");
        UsbInterface iface = dev.getInterface(0);
        UsbEndpoint out = null;
        for (int i = 0; i < iface.getEndpointCount(); i++) {
            UsbEndpoint ep = iface.getEndpoint(i);
            if (ep.getDirection() == android.hardware.usb.UsbConstants.USB_DIR_OUT) { out = ep; break; }
        }
        if (out == null) throw new IllegalStateException("no bulk-out endpoint");
        UsbDeviceConnection conn = m.openDevice(dev);
        if (conn == null || !conn.claimInterface(iface, true)) throw new IllegalStateException("cannot claim interface");
        try {
            int sent = conn.bulkTransfer(out, payload, payload.length, 5000);
            return sent == payload.length;
        } finally {
            conn.releaseInterface(iface);
            conn.close();
        }
    }
}
