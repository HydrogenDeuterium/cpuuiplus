package com.deu.cpuuiplus.diag;

import appeng.api.stacks.AEKey;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;

import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Encodes the server-side diagnosis into a single string for AE2's
 * {@code @GuiSync} field sync.
 *
 * <p>AE2 syncs only primitive/string fields, and its string limit is 32767
 * characters. The payload is therefore written into a {@link FriendlyByteBuf}
 * (using AE2's own key serialization, so no two keys can ever collide) and
 * base64-encoded. An empty string means "no diagnosis available".</p>
 */
public final class DiagCodec {

    private DiagCodec() {
    }

    /**
     * AE2's {@code @GuiSync} strings are limited to 32767 characters and are
     * written with {@code writeUtf}, which throws for longer values. Base64
     * expands the payload by 4/3, so the raw budget is kept below 14000 bytes;
     * entries are added in order until the budget is exhausted.
     */
    private static final int BYTE_BUDGET = 14000;

    private static final int MAX_ENTRIES = 4096;

    public static String encode(List<DiagEntry> entries) {
        if (entries == null || entries.isEmpty()) {
            return "";
        }
        List<byte[]> encoded = new ArrayList<>(Math.min(entries.size(), 128));
        int bytes = 0;
        for (DiagEntry entry : entries) {
            byte[] part = encodeEntry(entry);
            if (bytes + part.length > BYTE_BUDGET) {
                break;
            }
            encoded.add(part);
            bytes += part.length;
        }
        if (encoded.isEmpty()) {
            return "";
        }
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer(bytes + 4));
        try {
            buf.writeVarInt(encoded.size());
            for (byte[] part : encoded) {
                buf.writeBytes(part);
            }
            byte[] data = new byte[buf.readableBytes()];
            buf.readBytes(data);
            return Base64.getEncoder().encodeToString(data);
        } finally {
            buf.release();
        }
    }

    private static byte[] encodeEntry(DiagEntry entry) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer(64));
        try {
            AEKey.writeKey(buf, entry.key());
            buf.writeByte(entry.code().ordinal());
            buf.writeVarInt(entry.missing().size());
            for (DiagEntry.Missing missing : entry.missing()) {
                AEKey.writeKey(buf, missing.key());
                buf.writeVarLong(missing.amount());
            }
            byte[] data = new byte[buf.readableBytes()];
            buf.readBytes(data);
            return data;
        } finally {
            buf.release();
        }
    }

    /**
     * Decodes a payload produced by {@link #encode(List)}. Returns an empty map
     * for an empty or unreadable payload; a broken payload must never crash the
     * crafting screen.
     */
    public static Map<AEKey, DiagEntry> decode(String encoded) {
        if (encoded == null || encoded.isEmpty()) {
            return Map.of();
        }
        try {
            byte[] data = Base64.getDecoder().decode(encoded);
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.wrappedBuffer(data));
            try {
                int count = buf.readVarInt();
                if (count < 0 || count > MAX_ENTRIES) {
                    return Map.of();
                }
                Map<AEKey, DiagEntry> result = new HashMap<>(Math.max(4, count));
                for (int i = 0; i < count; i++) {
                    AEKey key = AEKey.readKey(buf);
                    DiagCode code = DiagCode.values()[buf.readByte() & 0xFF];
                    int missingCount = buf.readVarInt();
                    if (missingCount < 0 || missingCount > 64) {
                        return Map.of();
                    }
                    List<DiagEntry.Missing> missing = new ArrayList<>(missingCount);
                    for (int j = 0; j < missingCount; j++) {
                        missing.add(new DiagEntry.Missing(AEKey.readKey(buf), buf.readVarLong()));
                    }
                    if (key != null) {
                        result.put(key, new DiagEntry(key, code, List.copyOf(missing)));
                    }
                }
                return result;
            } finally {
                buf.release();
            }
        } catch (RuntimeException e) {
            return Map.of();
        }
    }
}
