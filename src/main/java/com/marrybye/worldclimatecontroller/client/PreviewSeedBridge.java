package com.marrybye.worldclimatecontroller.client;

/** Callback used by the create-world preview screen to write the chosen seed back to the parent screen. */
public interface PreviewSeedBridge {

    void applySeed(String seedText);
}
