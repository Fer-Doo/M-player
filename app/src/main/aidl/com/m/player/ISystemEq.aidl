package com.m.player;

interface ISystemEq {
    void apply(in float[] gainsDb, boolean enabled, int bassStrength, int preampMb) = 1;
    void destroy() = 16777114;
}




