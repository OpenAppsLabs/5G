package com.openappslabs.fiveg;

interface INetworkController {
    long getAllowedNetworkTypes(int subId);
    boolean setAllowedNetworkTypes(int subId, long bitmask);
    String resolveSimInfo(int targetSimIndex);
    String getSimSlotSummary();
    boolean setDefaultDataSlot(int slotIndex);
    int getServiceState(int subId);
    String getLiveStatus(int subId);
    void scheduleSafetyFallback(int subId, long nextTryBitmask, long defaultFallbackBitmask, long delayMs);
    void cancelSafetyFallback();
    void destroy();
}
