package com.voidprint.net;

import com.voidprint.Voidprint;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** 自定义网络包注册（mod bus，由主类挂上）。石碑面板只需要一个"成型"包。 */
public final class ModNetwork {
    private ModNetwork() {
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(SteleBuildPayload.TYPE, SteleBuildPayload.STREAM_CODEC, SteleBuildPayload::handle);
        Voidprint.LOGGER.debug("Voidprint network payloads registered");
    }
}
