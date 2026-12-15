package hunoia.luno.data;

/**
 * 主进程笔记快照回调：成功带快照 JSON（List<NoteSearchHit>），失败带原因。
 * 回调只传不可变快照，不传可变引用（architecture §12.1）。
 */
interface INotesReadCallback {
    void onResult(boolean ok, String notesJson, String error);
}
