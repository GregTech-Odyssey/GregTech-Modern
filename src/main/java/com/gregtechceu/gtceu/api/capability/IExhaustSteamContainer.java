package com.gregtechceu.gtceu.api.capability;

/**
 * 乏气容器能力标记。乏气是独立介质（减压后带水的蒸汽），只能进减压器或冷却塔，
 * 与普通蒸汽 {@link ISteamContainer} 用不同的能力类暴露，避免被普通机器取用。
 */
public interface IExhaustSteamContainer extends ISteamContainer {}
