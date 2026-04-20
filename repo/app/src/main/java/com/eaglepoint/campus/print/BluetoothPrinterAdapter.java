package com.eaglepoint.campus.print;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;

import java.io.OutputStream;
import java.util.UUID;

/** Local Bluetooth SPP printer adapter. Strictly paired-device only. */
public class BluetoothPrinterAdapter implements PrinterAdapter {
    private static final UUID SPP = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");
    private final String deviceAddress;

    public BluetoothPrinterAdapter(String deviceAddress) { this.deviceAddress = deviceAddress; }

    @Override public boolean isAvailable() {
        try {
            BluetoothAdapter a = BluetoothAdapter.getDefaultAdapter();
            if (a == null || !a.isEnabled()) return false;
            BluetoothDevice dev = a.getRemoteDevice(deviceAddress);
            return dev != null && dev.getBondState() == BluetoothDevice.BOND_BONDED;
        } catch (Throwable t) { return false; }
    }

    @Override public boolean print(byte[] payload) throws Exception {
        BluetoothAdapter a = BluetoothAdapter.getDefaultAdapter();
        if (a == null || !a.isEnabled()) throw new IllegalStateException("bt disabled");
        BluetoothDevice dev = a.getRemoteDevice(deviceAddress);
        if (dev.getBondState() != BluetoothDevice.BOND_BONDED) throw new IllegalStateException("not paired");
        try (BluetoothSocket sock = dev.createRfcommSocketToServiceRecord(SPP)) {
            sock.connect();
            try (OutputStream os = sock.getOutputStream()) {
                os.write(payload);
                os.flush();
            }
            return true;
        }
    }
}
