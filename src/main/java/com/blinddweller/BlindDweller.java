package com.blinddweller;

import com.blinddweller.net.Net;
import net.minecraftforge.fml.common.Mod;

@Mod(BlindDweller.ID)
public class BlindDweller {
    public static final String ID = "blinddweller";

    public BlindDweller() {
        Net.register();
    }
}
