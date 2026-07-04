// 导入Swing图形界面所有基础组件
import javax.swing.*;
import javax.swing.Box;
// 树形目录相关组件
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.DefaultTreeCellRenderer;
// 表格相关组件
import javax.swing.table.DefaultTableModel;
import javax.swing.table.DefaultTableCellRenderer;
// 绘图、事件监听工具包
import java.awt.*;
import java.awt.event.*;
// 集合工具：列表、栈、数组工具
import java.util.*;

class DirEntry {
    String name;                // 文件/文件夹名称
    boolean isDir;              // true=文件夹，false=普通文件
    int firstBlock;             // 该文件/文件夹占用磁盘的起始块号
    int size;                   // 文件字节大小，文件夹size固定为0
    DirEntry parent;            // 父目录节点，构建树形结构
    java.util.List<DirEntry> children; // 子文件/子文件夹列表

    DirEntry(String name, boolean isDir, int firstBlock, int size) {
        this.name = name;
        this.isDir = isDir;
        this.firstBlock = firstBlock;
        this.size = size;
        this.children = new java.util.ArrayList<>();
    }

    public String toString() {
        return name;
    }
}

class FileTreeCellRenderer extends DefaultTreeCellRenderer {
    private Icon folderIcon;
    private Icon fileIcon;

    public FileTreeCellRenderer() {
        // 获取系统默认树图标
        folderIcon = UIManager.getIcon("Tree.closedIcon");
        fileIcon = UIManager.getIcon("Tree.leafIcon");
        //if (folderIcon == null) {
        //    folderIcon = new ImageIcon(getClass().getResource("/images/folder.gif"));
        //}
        //if (fileIcon == null) {
        //    fileIcon = new ImageIcon(getClass().getResource("/images/file.gif"));
        //}
    }
     //重写渲染方法，根据节点类型切换图标
    @Override
    public Component getTreeCellRendererComponent(JTree tree, Object value,
            boolean sel, boolean expanded, boolean leaf, int row, boolean hasFocus) {
        super.getTreeCellRendererComponent(tree, value, sel, expanded, leaf, row, hasFocus);
        DefaultMutableTreeNode node = (DefaultMutableTreeNode) value;
        Object obj = node.getUserObject();
        // 判断当前节点是目录项，区分文件夹/文件图标
        if (obj instanceof DirEntry) {
            DirEntry entry = (DirEntry) obj;
            if (entry.isDir) {
                setIcon(folderIcon);
            } else {
                setIcon(fileIcon);
            }
        }
        return this;
    }
}

public class FileSystemSimulator extends JFrame {
    //磁盘硬件常量定义
    private static final int BLOCK_SIZE = 1024;// 单个磁盘块大小1KB
    private static final int TOTAL_BLOCKS = 64;//64个磁盘块
    private static final int FAT_FREE = 0;//fat标记空闲
    private static final int FAT_END = -1;//fat标记文件链表末尾块
    //磁盘与FAT核心数据结构
    private byte[][] disk = new byte[TOTAL_BLOCKS][BLOCK_SIZE];// 二维数组模拟物理磁盘，存储文件二进制内容
    private int[] fat = new int[TOTAL_BLOCKS];// FAT文件分配表数组
    private DirEntry root;//文件系统根目录节点
    private DirEntry currentDir;//当前打开的目录
    //GUI界面组件
    private JTree dirTree;// 左侧树形目录树
    private DefaultTreeModel treeModel;// 树形数据模型
    private JTable fileTable;// 右侧文件列表表格
    private DefaultTableModel tableModel;// 表格数据模型
    private JTextField pathField;// 顶部路径显示输入框
    private JTextArea outputArea;// 底部操作日志文本框
    private JPanel diskMapPanel;// 磁盘块可视化色块面板

    public FileSystemSimulator() {
        // 窗口基础配置
        setTitle("FAT文件系统模拟器");
        setSize(1000, 650);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);// 关闭窗口退出程序
        setLayout(new BorderLayout());// 窗口使用边界布局管理器

        initFS();// 初始化文件系统变量
        formatFS(); // 格式化磁盘，创建根目录
        // 左右分割面板：左侧目录树，右侧文件操作区
        JSplitPane splitPane = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT);
        //左侧目录树面板
        JPanel leftPanel = new JPanel(new BorderLayout());
        leftPanel.setBorder(BorderFactory.createTitledBorder("目录树"));
        // 初始化树根节点
        DefaultMutableTreeNode rootNode = new DefaultMutableTreeNode(root);
        treeModel = new DefaultTreeModel(rootNode);
        dirTree = new JTree(treeModel);
        dirTree.setRootVisible(true);// 显示根目录
        dirTree.setShowsRootHandles(true);// 显示展开折叠标记
        dirTree.setCellRenderer(new FileTreeCellRenderer());// 自定义图标渲染
        // 树形节点点击监听：切换当前目录
        dirTree.addTreeSelectionListener(e -> {
            DefaultMutableTreeNode node = (DefaultMutableTreeNode) dirTree.getLastSelectedPathComponent();
            if (node != null) {
                Object obj = node.getUserObject();
                if (obj instanceof DirEntry) {
                    DirEntry entry = (DirEntry) obj;
                    // 只有点击文件夹才切换目录
                    if (entry.isDir) {
                        currentDir = entry;
                        updatePath();
                        updateFileTable();
                    }
                }
            }
        });
        leftPanel.add(new JScrollPane(dirTree), BorderLayout.CENTER);
        splitPane.setLeftComponent(leftPanel);
        splitPane.setDividerLocation(200);// 分割线初始位置

        JPanel rightPanel = new JPanel(new BorderLayout());

        JPanel toolbarPanel = new JPanel(new FlowLayout());
        //右侧文件操作面板
        JButton upBtn = new JButton("↑ 上级目录");
        JButton refreshBtn = new JButton("刷新");
        JButton newFileBtn = new JButton("新建文件");
        JButton newDirBtn = new JButton("新建文件夹");
        JButton deleteBtn = new JButton("删除");
        JButton renameBtn = new JButton("重命名");
        JButton copyBtn = new JButton("复制");
        JButton pasteBtn = new JButton("粘贴");

        toolbarPanel.add(upBtn);
        toolbarPanel.add(refreshBtn);
        toolbarPanel.add(newFileBtn);
        toolbarPanel.add(newDirBtn);
        toolbarPanel.add(deleteBtn);
        toolbarPanel.add(renameBtn);
        toolbarPanel.add(copyBtn);
        toolbarPanel.add(pasteBtn);
        // 路径显示区域
        JPanel topPanel = new JPanel(new BorderLayout());
        topPanel.add(toolbarPanel, BorderLayout.NORTH);
        JPanel pathPanel = new JPanel(new BorderLayout());
        pathPanel.setBorder(BorderFactory.createEmptyBorder(5, 5, 5, 5));
        pathField = new JTextField();
        pathField.setEditable(false);
        pathField.setFont(new Font("宋体", Font.PLAIN, 14));
        pathPanel.add(pathField, BorderLayout.CENTER);
        topPanel.add(pathPanel, BorderLayout.CENTER);
        rightPanel.add(topPanel, BorderLayout.NORTH);
        // 文件列表表格初始化
        tableModel = new DefaultTableModel(new String[]{"名称", "类型", "大小(字节)", "起始块"}, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        fileTable = new JTable(tableModel);
        fileTable.setRowHeight(25);
        fileTable.setFont(new Font("宋体", Font.PLAIN, 13));
        // 设置各列宽度
        fileTable.getColumnModel().getColumn(0).setPreferredWidth(200);
        fileTable.getColumnModel().getColumn(1).setPreferredWidth(80);
        fileTable.getColumnModel().getColumn(2).setPreferredWidth(100);
        fileTable.getColumnModel().getColumn(3).setPreferredWidth(80);
        // 表格自定义渲染：名称列显示文件夹/文件图标
        fileTable.setDefaultRenderer(Object.class, new DefaultTableCellRenderer() {
            private Icon folderIcon = UIManager.getIcon("FileView.directoryIcon");
            private Icon fileIcon = UIManager.getIcon("FileView.fileIcon");

            @Override
            public Component getTableCellRendererComponent(JTable table, Object value,
                    boolean isSelected, boolean hasFocus, int row, int column) {
                super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
                if (column == 0) {
                    String type = (String) tableModel.getValueAt(row, 1);
                    if ("文件夹".equals(type)) {
                        setIcon(folderIcon);
                    } else {
                        setIcon(fileIcon);
                    }
                } else {
                    setIcon(null);
                }
                return this;
            }
        });
        // 表格双击监听：双击文件夹进入目录，双击文件打开编辑窗口
        fileTable.addMouseListener(new MouseAdapter() {
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) {
                    int row = fileTable.getSelectedRow();
                    if (row >= 0) {
                        String name = (String) tableModel.getValueAt(row, 0);
                        DirEntry entry = findEntry(currentDir, name);
                        if (entry != null && entry.isDir) {
                            // 双击文件夹，切换目录
                            currentDir = entry;
                            updatePath();
                            updateFileTable();
                            expandTreeTo(entry);
                        } else if (entry != null && !entry.isDir) {
                            // 双击文件，打开文件编辑窗口
                            readAndShowFile(entry);
                        }
                    }
                }
            }
        });

        rightPanel.add(new JScrollPane(fileTable), BorderLayout.CENTER);

        splitPane.setRightComponent(rightPanel);
        add(splitPane, BorderLayout.CENTER);
        //底部面板（操作日志 + 磁盘可视化）
        JPanel bottomPanel = new JPanel(new BorderLayout());
        JSplitPane bottomSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT);
        //左下
        JPanel outputPanel = new JPanel(new BorderLayout());
        outputPanel.setBorder(BorderFactory.createTitledBorder("操作信息"));
        outputArea = new JTextArea(6, 50);
        outputArea.setEditable(false);
        outputArea.setFont(new Font("宋体", Font.PLAIN, 12));
        outputPanel.add(new JScrollPane(outputArea), BorderLayout.CENTER);
        bottomSplit.setLeftComponent(outputPanel);
        //右下
        JPanel diskPanel = new JPanel(new BorderLayout());
        diskPanel.setBorder(BorderFactory.createTitledBorder("磁盘块使用图"));
        diskMapPanel = new JPanel(new GridLayout(8, 8, 2, 2));
        diskMapPanel.setPreferredSize(new Dimension(250, 200));
        diskPanel.add(new JScrollPane(diskMapPanel), BorderLayout.CENTER);
        // 磁盘容量统计文字
        JPanel statsPanel = new JPanel(new FlowLayout(FlowLayout.LEFT));
        statsPanel.add(new JLabel("总容量: " + (TOTAL_BLOCKS * BLOCK_SIZE / 1024) + " KB  |  "));
        statsPanel.add(new JLabel("系统保留: 4块  |  "));
        statsPanel.add(new JLabel("已用: "));
        JLabel usedLabel = new JLabel("0 KB");
        statsPanel.add(usedLabel);
        statsPanel.add(new JLabel("  |  "));
        statsPanel.add(new JLabel("可用: "));
        JLabel freeLabel = new JLabel("" + ((TOTAL_BLOCKS - 4) * BLOCK_SIZE / 1024) + " KB");
        statsPanel.add(freeLabel);
        diskPanel.add(statsPanel, BorderLayout.SOUTH);

        bottomSplit.setRightComponent(diskPanel);
        bottomSplit.setDividerLocation(500);

        bottomPanel.add(bottomSplit, BorderLayout.CENTER);
        // 底部功能按钮：查看FAT表、格式化磁盘
        JPanel actionPanel = new JPanel(new FlowLayout());
        JButton showFatBtn = new JButton("查看FAT表");
        JButton formatBtn = new JButton("格式化");
        actionPanel.add(showFatBtn);
        actionPanel.add(formatBtn);
        bottomPanel.add(actionPanel, BorderLayout.SOUTH);

        add(bottomPanel, BorderLayout.SOUTH);
        //所有按钮点击事件
        // 返回上级目录
        upBtn.addActionListener(e -> {
            if (currentDir != null && currentDir.parent != null) {
                currentDir = currentDir.parent;
                updatePath();
                updateFileTable();
                expandTreeTo(currentDir);
            }
        });
        // 刷新界面数据
        refreshBtn.addActionListener(e -> {
            updateFileTable();
            updateDiskMap();
        });
        // 新建文件弹窗逻辑
        newFileBtn.addActionListener(e -> {
            JTextField nameField = new JTextField(15);
            JTextField sizeField = new JTextField(10);
            JPanel panel = new JPanel();
            panel.add(new JLabel("文件名:"));
            panel.add(nameField);
            panel.add(Box.createHorizontalStrut(15));
            panel.add(new JLabel("大小(字节):"));
            panel.add(sizeField);
            panel.add(new JLabel("(每块1KB)"));

            int result = JOptionPane.showConfirmDialog(this, panel, "新建文件",
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);

            if (result == JOptionPane.OK_OPTION) {
                String name = nameField.getText().trim();
                if (name.isEmpty()) {
                    JOptionPane.showMessageDialog(this, "文件名不能为空!", "错误", JOptionPane.ERROR_MESSAGE);
                    return;
                }
                int size = 0;
                String sizeStr = sizeField.getText().trim();
                // 解析文件大小数字
                if (!sizeStr.isEmpty()) {
                    try {
                        size = Integer.parseInt(sizeStr);
                        if (size < 0) {
                            JOptionPane.showMessageDialog(this, "文件大小不能为负数!", "错误", JOptionPane.ERROR_MESSAGE);
                            return;
                        }
                    } catch (NumberFormatException ex) {
                        JOptionPane.showMessageDialog(this, "请输入有效的数字!", "错误", JOptionPane.ERROR_MESSAGE);
                        return;
                    }
                }
                // 创建文件，分配磁盘块
                if (createFile(currentDir, name)) {
                    DirEntry newFile = findEntry(currentDir, name);
                    // 如果自定义了文件大小，填充默认'A'字符
                    if (size > 0 && newFile != null) {
                        char[] content = new char[size];
                        Arrays.fill(content, 'A');
                        writeFileContent(newFile, new String(content));
                        int blocks = (size + BLOCK_SIZE - 1) / BLOCK_SIZE;
                        appendOutput("文件 '" + name + "' 创建成功，大小 " + size + " 字节，占用 " + blocks + " 个块");
                    } else {
                        appendOutput("文件 '" + name + "' 创建成功");
                    }
                    // 刷新全部界面
                    updateFileTable();
                    updateDiskMap();
                    updateTree();
                } else {
                    JOptionPane.showMessageDialog(this, "文件已存在或磁盘空间不足!", "错误", JOptionPane.ERROR_MESSAGE);
                }
            }
        });
        // 新建文件夹
        newDirBtn.addActionListener(e -> {
            String name = JOptionPane.showInputDialog(this, "请输入文件夹名称:", "新建文件夹", JOptionPane.PLAIN_MESSAGE);
            if (name != null && !name.trim().isEmpty()) {
                if (createDir(currentDir, name.trim())) {
                    appendOutput("文件夹 '" + name + "' 创建成功");
                    updateFileTable();
                    updateDiskMap();
                    updateTree();
                } else {
                    JOptionPane.showMessageDialog(this, "文件夹已存在或磁盘空间不足!", "错误", JOptionPane.ERROR_MESSAGE);
                }
            }
        });
        // 删除选中文件/文件夹
        deleteBtn.addActionListener(e -> {
            int row = fileTable.getSelectedRow();
            if (row < 0) {
                JOptionPane.showMessageDialog(this, "请先在列表中选中要删除的文件或文件夹!", "提示", JOptionPane.INFORMATION_MESSAGE);
                return;
            }
            String name = (String) tableModel.getValueAt(row, 0);
            DirEntry entry = findEntry(currentDir, name);
            if (entry != null) {
                int confirm = JOptionPane.showConfirmDialog(this, "确定删除 '" + name + "' 吗?", "确认删除", JOptionPane.YES_NO_OPTION);
                if (confirm == JOptionPane.YES_OPTION) {
                    if (deleteEntry(entry)) {
                        appendOutput("'" + name + "' 删除成功");
                        updateFileTable();
                        updateDiskMap();
                        updateTree();
                    } else {
                        JOptionPane.showMessageDialog(this, "删除失败!", "错误", JOptionPane.ERROR_MESSAGE);
                    }
                }
            }
        });
        // 重命名文件/文件夹
        renameBtn.addActionListener(e -> {
            int row = fileTable.getSelectedRow();
            if (row < 0) {
                JOptionPane.showMessageDialog(this, "请先在列表中选中要重命名的文件或文件夹!", "提示", JOptionPane.INFORMATION_MESSAGE);
                return;
            }
            String oldName = (String) tableModel.getValueAt(row, 0);
            DirEntry entry = findEntry(currentDir, oldName);
            if (entry != null) {
                String newName = (String) JOptionPane.showInputDialog(this, "当前名称: " + oldName + "\n请输入新名称:", "重命名", JOptionPane.PLAIN_MESSAGE, null, null, oldName);
                if (newName != null && !newName.trim().isEmpty() && !newName.equals(oldName)) {
                    if (renameEntry(entry, newName.trim())) {
                        appendOutput("重命名成功: " + oldName + " → " + newName.trim());
                        updateFileTable();
                        updateTree();
                    } else {
                        JOptionPane.showMessageDialog(this, "该名称已存在!", "错误", JOptionPane.ERROR_MESSAGE);
                    }
                }
            }
        });
        // 复制文件/文件夹到剪贴板缓存
        copyBtn.addActionListener(e -> {
            int row = fileTable.getSelectedRow();
            if (row < 0) {
                JOptionPane.showMessageDialog(this, "请先在列表中选中要复制的文件或文件夹!", "提示", JOptionPane.INFORMATION_MESSAGE);
                return;
            }
            String name = (String) tableModel.getValueAt(row, 0);
            DirEntry entry = findEntry(currentDir, name);
            if (entry != null) {
                copyEntryToClipboard(entry);
                appendOutput("已复制 '" + name + "'，可粘贴到其他目录");
            }
        });
        // 粘贴剪贴板内容到当前目录
        pasteBtn.addActionListener(e -> {
            pasteFromClipboard(currentDir);
        });
        // 打开FAT表弹窗
        showFatBtn.addActionListener(e -> {
            showFatTableDialog();
        });
        // 格式化磁盘
        formatBtn.addActionListener(e -> {
            int confirm = JOptionPane.showConfirmDialog(this, "警告: 格式化将清除所有数据! 确定继续?", "格式化确认", JOptionPane.YES_NO_OPTION);
            if (confirm == JOptionPane.YES_OPTION) {
                formatFS();
                appendOutput("格式化完成!");
                updateFileTable();
                updateDiskMap();
                updateTree();
            }
        });

        updatePath();
        updateFileTable();
        updateDiskMap();
        updateTree();
    }
    //FAT分配表
    private void showFatTableDialog() {
        JDialog dialog = new JDialog(this, "FAT文件分配表", true);
        dialog.setSize(600, 450);
        dialog.setLocationRelativeTo(this);

        JPanel mainPanel = new JPanel(new BorderLayout());
        // 初始化FAT表格模型
        DefaultTableModel fatTableModel = new DefaultTableModel(
            new String[]{"块号", "下一块", "状态"}, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };

        for (int i = 0; i < TOTAL_BLOCKS; i++) {
            String nextBlock;
            String status;

            if (i < 4) {
                nextBlock = "-";
                status = "系统保留";
            } else if (fat[i] == FAT_FREE) {
                nextBlock = "-";
                status = "空闲";
            } else if (fat[i] == FAT_END) {
                nextBlock = "END";
                status = "文件尾";
            } else {
                nextBlock = String.valueOf(fat[i]);
                status = "已分配";
            }

            fatTableModel.addRow(new Object[]{i, nextBlock, status});
        }

        JTable fatTable = new JTable(fatTableModel);
        fatTable.setRowHeight(20);
        fatTable.setFont(new Font("宋体", Font.PLAIN, 12));
        fatTable.getColumnModel().getColumn(0).setPreferredWidth(60);
        fatTable.getColumnModel().getColumn(1).setPreferredWidth(80);
        fatTable.getColumnModel().getColumn(2).setPreferredWidth(80);
        // 表格行背景色区分不同块状态
        fatTable.setDefaultRenderer(Object.class, new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable table, Object value,
                    boolean isSelected, boolean hasFocus, int row, int column) {
                super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
                String status = (String) table.getModel().getValueAt(row, 2);
                if (!isSelected) {
                    if ("系统保留".equals(status)) {
                        setBackground(Color.LIGHT_GRAY);
                    } else if ("空闲".equals(status)) {
                        setBackground(new Color(200, 255, 200));
                    } else if ("文件尾".equals(status)) {
                        setBackground(new Color(255, 200, 200));
                    } else {
                        setBackground(new Color(255, 230, 200));
                    }
                }
                return this;
            }
        });

        JScrollPane scrollPane = new JScrollPane(fatTable);
        mainPanel.add(scrollPane, BorderLayout.CENTER);
        // 底部FAT原理文字说明
        JPanel infoPanel = new JPanel(new FlowLayout(FlowLayout.LEFT));
        infoPanel.setBorder(BorderFactory.createTitledBorder("FAT表说明"));
        JTextArea infoText = new JTextArea(
            "FAT表（文件分配表）用数组实现：\n" +
            "  - 数组下标 = 磁盘块号 (0~63)\n" +
            "  - 数组值 = 下一个存储块的块号\n" +
            "  - 0 = 空闲块，可以分配\n" +
            "  - -1(END) = 文件的最后一块\n" +
            "  - 正整数 = 指向下一块的编号\n" +
            "示例：文件占3块(4→5→6)，则 fat[4]=5, fat[5]=6, fat[6]=END\n" +
            "每块大小：1KB (1024字节)   总容量：64KB",
            8, 55);
        infoText.setEditable(false);
        infoText.setFont(new Font("宋体", Font.PLAIN, 12));
        infoPanel.add(infoText);
        mainPanel.add(infoPanel, BorderLayout.SOUTH);

        dialog.add(mainPanel);
        dialog.setVisible(true);
    }

    private DirEntry clipboardEntry = null;// 复制剪贴板缓存对象
    //复制目录/文件到剪贴板缓存
    private void copyEntryToClipboard(DirEntry entry) {
        clipboardEntry = entry;
    }
    //粘贴剪贴板内容到目标目录
    private void pasteFromClipboard(DirEntry destDir) {
        if (clipboardEntry == null) {
            JOptionPane.showMessageDialog(this, "剪贴板为空!", "提示", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        if (findEntry(destDir, clipboardEntry.name) != null) {
            JOptionPane.showMessageDialog(this, "目标位置已存在同名文件/文件夹!", "错误", JOptionPane.ERROR_MESSAGE);
            return;
        }
        // 粘贴文件夹：递归复制所有子内容
        if (clipboardEntry.isDir) {
            if (createDir(destDir, clipboardEntry.name)) {
                DirEntry newDir = findEntry(destDir, clipboardEntry.name);
                copyDirContents(clipboardEntry, newDir);
                appendOutput("文件夹粘贴成功");
            }
        } else {// 粘贴普通文件：复制文件内容
            String content = readFileContent(clipboardEntry);
            if (createFile(destDir, clipboardEntry.name)) {
                DirEntry newFile = findEntry(destDir, clipboardEntry.name);
                writeFileContent(newFile, content);
                appendOutput("文件粘贴成功");
            }
        }
        updateFileTable();
        updateDiskMap();
        updateTree();
    }
    //递归复制文件夹所有子文件、子目录
    private void copyDirContents(DirEntry src, DirEntry dest) {
        for (DirEntry child : src.children) {// 跳过虚拟目录. 和..
            if (child.name.equals(".") || child.name.equals("..")) continue;
            if (child.isDir) {
                createDir(dest, child.name);
                DirEntry newChild = findEntry(dest, child.name);
                copyDirContents(child, newChild);
            } else {
                String content = readFileContent(child);
                createFile(dest, child.name);
                DirEntry newChild = findEntry(dest, child.name);
                writeFileContent(newChild, content);
            }
        }
    }

    private void updatePath() {
        StringBuilder path = new StringBuilder("根目录/");
        DirEntry dir = currentDir;
        Stack<String> parts = new Stack<>();
        // 从当前目录向上遍历到根，存入栈
        while (dir != null && dir != root) {
            parts.push(dir.name);
            dir = dir.parent;
        }// 出栈拼接完整路径
        while (!parts.isEmpty()) {
            path.append(parts.pop()).append("/");
        }
        pathField.setText(path.toString());
    }
    //刷新右侧文件列表表格
    private void updateFileTable() {
        tableModel.setRowCount(0);// 清空表格所有行
        if (currentDir == null) return;
        int files = 0, dirs = 0;
        // 遍历当前目录所有子项
        for (DirEntry entry : currentDir.children) {
            if (entry.name.equals(".") || entry.name.equals("..")) continue;
            tableModel.addRow(new Object[]{
                    entry.name,
                    entry.isDir ? "文件夹" : "文件",
                    entry.size,
                    entry.firstBlock
            });
            if (entry.isDir) dirs++;
            else files++;
        }
        appendOutput("当前目录: " + pathField.getText() + " | 文件: " + files + " | 文件夹: " + dirs);
    }
    //重绘底部磁盘块可视化色块面板
    private void updateDiskMap() {
        diskMapPanel.removeAll();// 清空原有色块
        for (int i = 0; i < TOTAL_BLOCKS; i++) {
            JLabel label = new JLabel(String.valueOf(i), JLabel.CENTER);
            label.setFont(new Font("Arial", Font.PLAIN, 10));
            label.setOpaque(true);
            if (i < 4) {
                label.setBackground(Color.gray);// 系统保留块：灰色
                label.setForeground(Color.white);
            } else if (fat[i] == FAT_FREE) {
                label.setBackground(Color.green);// 空闲块：绿色
            } else {
                label.setBackground(Color.red);// 已占用块：红色
            }
            diskMapPanel.add(label);
        }
        diskMapPanel.revalidate();
        diskMapPanel.repaint();
    }
    //重建左侧树形目录结构
    private void updateTree() {
        DefaultMutableTreeNode rootNode = new DefaultMutableTreeNode(root);
        buildTreeNode(root, rootNode);
        treeModel.setRoot(rootNode);
        dirTree.expandRow(0);// 默认展开根目录
    }
    //递归构建树形节点
    private void buildTreeNode(DirEntry dir, DefaultMutableTreeNode node) {
        for (DirEntry child : dir.children) {
            if (child.name.equals(".") || child.name.equals("..")) continue;
            DefaultMutableTreeNode childNode = new DefaultMutableTreeNode(child);
            childNode.setAllowsChildren(child.isDir);
            node.add(childNode);
            if (child.isDir) {
                buildTreeNode(child, childNode);
            }
        }
    }
    //自动展开树形目录到指定节点
    private void expandTreeTo(DirEntry entry) {
        Stack<DirEntry> stack = new Stack<>();
        DirEntry dir = entry;
        while (dir != null) {
            stack.push(dir);
            dir = dir.parent;
        }
        Vector<Object> path = new Vector<>();
        while (!stack.isEmpty()) {
            DirEntry d = stack.pop();
            path.add(d);
        }
        dirTree.setSelectionPath(new javax.swing.tree.TreePath(path));
        dirTree.expandPath(new javax.swing.tree.TreePath(path));
    }
    //读取文件内容并弹出编辑窗口
    private void readAndShowFile(DirEntry entry) {
        String content = readFileContent(entry);
        if (content != null) {
            JTextArea textArea = new JTextArea(content, 20, 60);
            textArea.setFont(new Font("宋体", Font.PLAIN, 14));
            textArea.setEditable(true);
            int result = JOptionPane.showConfirmDialog(this,
                    new JScrollPane(textArea),
                    "文件内容 - " + entry.name,
                    JOptionPane.OK_CANCEL_OPTION);
            if (result == JOptionPane.OK_OPTION) {
                writeFileContent(entry, textArea.getText());
                appendOutput("文件 '" + entry.name + "' 已保存");
                updateFileTable();
                updateDiskMap();
            }
        }
    }
    //初始化文件系统全局变量，置空
    private void initFS() {
        root = null;
        currentDir = null;
        clipboardEntry = null;
    }
    //格式化磁盘：重置FAT表、清空磁盘、创建根目录
    private void formatFS() {// 重置FAT数组
        for (int i = 0; i < TOTAL_BLOCKS; i++) {
            if (i < 4) fat[i] = -2;// 前4块系统保留
            else fat[i] = FAT_FREE;// 用户块全部标记空闲
        }
        root = new DirEntry("根目录", true, 0, 0);
        root.parent = null;
        currentDir = root;// 默认打开根目录
    }
    //在指定目录下根据名称查找子文件/文件夹
    private DirEntry findEntry(DirEntry dir, String name) {
        for (DirEntry entry : dir.children) {
            if (entry.name.equals(name)) return entry;
        }
        return null;
    }
    //分配一个空闲磁盘块
    private int allocBlock() {// 从第4块开始分配，跳过系统保留区
        for (int i = 4; i < TOTAL_BLOCKS; i++) {
            if (fat[i] == FAT_FREE) {
                fat[i] = -2;// 临时标记占用
                return i;
            }
        }
        return -1;
    }
    //释放文件占用的整条FAT链表所有磁盘块
    private void freeBlocks(int start) {
        if (start <= 0) return;
        int block = start;
        // 顺着FAT链表循环释放每一块
        while (block != FAT_END && block != FAT_FREE && block >= 4 && block < TOTAL_BLOCKS) {
            int next = fat[block];
            fat[block] = FAT_FREE;// 标记为空闲
            Arrays.fill(disk[block], (byte) 0);// 清空磁盘块数据
            block = next;
        }
    }
    //在父目录创建新文件
    private boolean createFile(DirEntry parent, String name) {
        if (findEntry(parent, name) != null) return false;
        int block = allocBlock();
        if (block < 0) return false;
        fat[block] = FAT_END;// 空文件只有一块，直接标记末尾
        DirEntry entry = new DirEntry(name, false, block, 0);
        entry.parent = parent;
        parent.children.add(entry);
        return true;
    }
    //在父目录创建新文件夹
    private boolean createDir(DirEntry parent, String name) {
        if (findEntry(parent, name) != null) return false;
        int block = allocBlock();
        if (block < 0) return false;
        fat[block] = FAT_END;
        DirEntry entry = new DirEntry(name, true, block, 0);
        entry.parent = parent;
        parent.children.add(entry);
        return true;
    }
    //删除文件/文件夹，释放磁盘空间
    private boolean deleteEntry(DirEntry entry) {
        if (entry.isDir) {// 如果是文件夹，先递归删除所有子项
            for (int i = entry.children.size() - 1; i >= 0; i--) {
                DirEntry child = entry.children.get(i);
                deleteEntry(child);
            }
        }
        freeBlocks(entry.firstBlock);
        if (entry.parent != null) {
            entry.parent.children.remove(entry);
        }
        return true;
    }
    //重命名
    private boolean renameEntry(DirEntry entry, String newName) {
        if (findEntry(entry.parent, newName) != null) return false;
        entry.name = newName;
        return true;
    }
    //读取文件全部内容，按FAT链表分块拼接
    private String readFileContent(DirEntry entry) {
        if (entry.isDir) return "";
        if (entry.size == 0) return "";
        byte[] data = new byte[entry.size];
        int pos = 0;
        int block = entry.firstBlock;
        // 遍历FAT整条链表读取所有块
        while (pos < entry.size && block != FAT_END && block >= 4) {
            int chunk = Math.min(BLOCK_SIZE, entry.size - pos);
            System.arraycopy(disk[block], 0, data, pos, chunk);
            pos += chunk;
            block = fat[block];
        }
        return new String(data);
    }
    //写入文件内容，自动分配/释放磁盘块、构建FAT链表
    private void writeFileContent(DirEntry entry, String content) {
        if (entry.isDir) return;
        freeBlocks(entry.firstBlock);
        byte[] data = (content == null) ? new byte[0] : content.getBytes();
        int len = data.length;
        int blocksNeeded;
        if (len == 0) {
            blocksNeeded = 1;
        } else {
            blocksNeeded = (len + BLOCK_SIZE - 1) / BLOCK_SIZE;
        }
        int firstBlock = allocBlock();
        if (firstBlock < 0) return;
        entry.firstBlock = firstBlock;
        int block = firstBlock;
        int pos = 0;
        // 循环分块写入磁盘，构建FAT链表
        while (pos < len) {
            int chunk = Math.min(BLOCK_SIZE, len - pos);
            if (chunk > 0) {
                System.arraycopy(data, pos, disk[block], 0, chunk);
            }
            pos += chunk;
            // 未写完，分配下一块并建立链表关系
            if (pos < len) {
                int next = allocBlock();
                if (next < 0) {
                    fat[block] = FAT_END;
                    entry.size = pos;
                    return;
                }
                fat[block] = next;
                block = next;
            } else {
                fat[block] = FAT_END;// 最后一块标记结束
            }
        }
        if (len == 0) {
            fat[firstBlock] = FAT_END;
        }
        entry.size = len;
    }
    //向底部操作日志追加一行文本
    private void appendOutput(String text) {
        outputArea.append(text + "\n");
        outputArea.setCaretPosition(outputArea.getDocument().getLength());
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            new FileSystemSimulator().setVisible(true);
        });
    }
}
