package emu.lunarcore.server.packet.send;

import java.util.List;

import emu.lunarcore.game.inventory.GameItem;
import emu.lunarcore.proto.BuyGoodsCsReqOuterClass.BuyGoodsCsReq;
import emu.lunarcore.server.packet.BasePacket;
import emu.lunarcore.server.packet.CmdId;
import emu.lunarcore.server.packet.NativeGameplay4752;

public class PacketBuyGoodsScRsp extends BasePacket {

    public PacketBuyGoodsScRsp(NativeGameplay4752.BuyGoodsReq req, List<GameItem> items) {
        super(CmdId.BuyGoodsScRsp);

        if (items != null) {
            this.setData(NativeGameplay4752.encodeBuyGoodsScRsp(
                    0, req.shopId(), req.goodsId(), Math.max(1, req.goodsNum()), items));
        } else {
            this.setData(NativeGameplay4752.encodeBuyGoodsScRsp(
                    1, req.shopId(), req.goodsId(), 0, null));
        }
    }

    public PacketBuyGoodsScRsp(BuyGoodsCsReq req, List<GameItem> items) {
        super(CmdId.BuyGoodsScRsp);

        if (items != null) {
            this.setData(NativeGameplay4752.encodeBuyGoodsScRsp(
                    0, req.getShopId(), req.getGoodsId(), Math.max(1, req.getGoodsNum()), items));
        } else {
            this.setData(NativeGameplay4752.encodeBuyGoodsScRsp(
                    1, req.getShopId(), req.getGoodsId(), 0, null));
        }
    }
}
