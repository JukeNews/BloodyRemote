package com.pcremote.app;

import java.util.Locale;

final class SpanishVoice {
    private SpanishVoice() {}

    static String action(String speech) {
        String command = speech.toLowerCase(Locale.ROOT).trim().replaceFirst("[.!?]+$", "");
        switch (command) {
            case "reproducir": case "reproduce": case "pausar": case "pausa":
                return "key:media_play_pause";
            case "silenciar": case "silencia": case "quitar silencio": return "key:volume_mute";
            case "subir volumen": case "sube el volumen": case "sube volumen": return "key:volume_up";
            case "bajar volumen": case "baja el volumen": case "baja volumen": return "key:volume_down";
            case "siguiente": return "key:media_next";
            case "anterior": case "atrás": return "key:media_prev";
            case "bloquear": case "bloquea la pc": return "power:lock";
            case "suspender": case "suspende la pc": return "power:sleep";
            default: return null;
        }
    }

    static String dictation(String speech) {
        return speech.trim().replaceFirst("(?i)^escrib(?:e|ir)[:,]?\\s+", "");
    }
}
