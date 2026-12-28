package android.net.wifi;

public class WifiInfo {
    private final int ip;

    WifiInfo(int ip) { this.ip = ip; }

    public int getIpAddress() { return ip; }
}
