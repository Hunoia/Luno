package hunoia.luno.data;

import hunoia.luno.data.INotesReadCallback;

/**
 * 主进程笔记只读入口。:service 的快搜面板通过 bind 拉一份笔记快照；
 * 笔记 Room 只在主进程打开，跨进程只传快照（architecture §6 / §11.7）。
 */
interface INotesReadService {
    void recent(int limit, INotesReadCallback callback);
}
