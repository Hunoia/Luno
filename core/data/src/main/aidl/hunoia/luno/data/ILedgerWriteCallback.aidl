package hunoia.luno.data;

/** 写入口回调；oneway 避免服务端在 Binder 线程上等客户端。 */
oneway interface ILedgerWriteCallback {
    void onResult(boolean ok, String entryId, String error);
}
