package com.m.player;

interface ISystemEq {
    void apply(in float[] gainsDb, boolean enabled, boolean viper) = 1;
    void destroy() = 16777114;
}




