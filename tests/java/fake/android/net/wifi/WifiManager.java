package android.net.wifi;

import java.util.List;

public class WifiManager {
    public boolean enabled;
    public int ip;
    public int reconnects;
    public int enableCalls;
    public boolean refuseEnable;
    public List<WifiConfiguration> networks;

    public boolean setWifiEnabled(boolean on) {
        enableCalls++;
        if (!refuseEnable) enabled = on;
        return true;
    }

    public boolean isWifiEnabled() { return enabled; }
    public WifiInfo getConnectionInfo() { return new WifiInfo(ip); }
    public List<WifiConfiguration> getConfiguredNetworks() { return networks; }

    public boolean reconnect() {
        reconnects++;
        return true;
    }
}
