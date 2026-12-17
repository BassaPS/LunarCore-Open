package emu.lunarcore.server.packet;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Collection;

import emu.lunarcore.game.inventory.GameItem;
import us.hebi.quickbuf.ProtoSink;

/** Native 4.7.52 ItemList/Item binary encoder (ItemList.item_list=10; Item: unique_id=4, num=5, promotion=10, rank=11, main_affix_id=13, level=14, item_id=15). */
public final class NativeItemList4752 {
    private NativeItemList4752() {}

    public static byte[] encode(Collection<GameItem> items) {
        if (items == null || items.isEmpty()) return new byte[0];
        var bytes = new ByteArrayOutputStream();
        var output = ProtoSink.newInstance(bytes);
        try {
            for (GameItem item : items) {
                if (item == null || item.getItemId() <= 0 || item.getCount() <= 0) continue;
                byte[] entry = encodeItem(item);
                output.writeUInt32NoTag((10 << 3) | 2);
                output.writeUInt32NoTag(entry.length);
                output.writeRawBytes(entry);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Could not encode native 4.7.52 ItemList", e);
        }
        return bytes.toByteArray();
    }

    public static void writeField(ProtoSink output, int fieldNumber, Collection<GameItem> items) throws IOException {
        byte[] payload = encode(items);
        if (payload.length == 0) return;
        output.writeUInt32NoTag((fieldNumber << 3) | 2);
        output.writeUInt32NoTag(payload.length);
        output.writeRawBytes(payload);
    }

    private static byte[] encodeItem(GameItem item) throws IOException {
        var bytes = new ByteArrayOutputStream();
        var out = ProtoSink.newInstance(bytes);
        if (item.getInternalUid() > 0) out.writeUInt32(4, item.getInternalUid());
        if (item.getCount() > 0) out.writeUInt32(5, item.getCount());
        if (item.getPromotion() > 0) out.writeUInt32(10, item.getPromotion());
        if (item.getRank() > 0) out.writeUInt32(11, item.getRank());
        if (item.getMainAffix() > 0) out.writeUInt32(13, item.getMainAffix());
        if (item.getLevel() > 0) out.writeUInt32(14, item.getLevel());
        out.writeUInt32(15, item.getItemId());
        return bytes.toByteArray();
    }
}
