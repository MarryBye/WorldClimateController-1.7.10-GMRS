package com.marrybye.worldclimatecontroller.api;

/**
 * Client-side weather temperature override (for example Snowfall's absolute winter precipitation rendering). WCC owns
 * the single vanilla client weather temperature hook; seasonal mods only register a modifier here.
 */
public interface ClientTemperatureModifier {

    float modifyTemperature(float temperature, int height);
}
