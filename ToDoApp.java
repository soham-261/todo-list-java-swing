/*
 * To-Do List Application - Java Swing (single-file version)
 *
 * Compile:  javac ToDoApp.java
 * Run:      java ToDoApp
 * (On JDK 11+ you can also run it directly with:  java ToDoApp.java)
 *
 * Tasks are saved automatically in "tasks.dat" in the folder you run the program from.
 */
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.OutputStreamWriter;
import java.io.Serializable;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.text.ParseException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.SortedSet;
import java.util.TreeSet;
import javax.swing.AbstractAction;
import javax.swing.AbstractButton;
import javax.swing.Action;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.InputMap;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.JToggleButton;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.SpinnerDateModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.UIManager;
import javax.swing.UnsupportedLookAndFeelException;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.plaf.ColorUIResource;
import javax.swing.plaf.FontUIResource;
import javax.swing.plaf.metal.MetalLookAndFeel;
import javax.swing.plaf.metal.OceanTheme;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.TableCellRenderer;

/** Entry point of the To-Do List application. */
public class ToDoApp {
    public static void main(String[] args) {
        // Swing programs should always be started on the Event Dispatch Thread
        SwingUtilities.invokeLater(() -> {
            Theme.apply(false);
            TaskManager manager = new TaskManager(new File("tasks.dat"));
            manager.load();
            new MainFrame(manager, true).setVisible(true);
        });
    }
}

// ======================================================================

/** The application window. All the real work is done by MainPanel. */
class MainFrame extends JFrame {
    private final MainPanel panel;

    public MainFrame(TaskManager manager, boolean enableReminders) {
        super("My To-Do List");
        panel = new MainPanel(manager, enableReminders);
        setJMenuBar(panel.getMenuBar());
        setContentPane(panel);

        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent e) { panel.exitApplication(); }
        });
        setMinimumSize(new Dimension(980, 520));
        setSize(1080, 680);
        setLocationRelativeTo(null);
    }
}

// ======================================================================

/**
 * The main screen: header, tool bar, search/filter bar, task table and status bar.
 * It is a JPanel so that it can be placed inside the JFrame (see MainFrame).
 */
class MainPanel extends JPanel {
    private static final String ALL_CATEGORIES = "All Categories";

    private final TaskManager manager;
    final TaskTableModel model;
    JTable table;
    private final JMenuBar menuBar;

    // filter controls
    final JTextField searchField = new JTextField(16);
    final JComboBox<String> statusFilter =
            new JComboBox<>(new String[]{"All", "Pending", "Completed", "Overdue"});
    final JComboBox<String> priorityFilter =
            new JComboBox<>(new String[]{"All", "High", "Medium", "Low"});
    final JComboBox<String> categoryFilter = new JComboBox<>();
    final JComboBox<String> sortBox =
            new JComboBox<>(new String[]{"Due date", "Priority", "Title (A-Z)", "Newest first"});
    private boolean updatingFilters = false; // stops listeners firing while we rebuild the combo boxes

    // status bar
    private final JLabel statsLabel = new JLabel();
    private final JLabel messageLabel = new JLabel(" ", SwingConstants.RIGHT);
    private final JProgressBar progressBar = new JProgressBar(0, 100);
    private final Timer messageTimer;

    // header / theme
    private final JPanel header = new JPanel(new BorderLayout());
    final JToggleButton darkToggle = new JToggleButton("Dark Mode");
    private final JCheckBoxMenuItem darkMenuItem = new JCheckBoxMenuItem("Dark Mode");

    // actions (shared by buttons, menu items, keyboard shortcuts and the right-click menu)
    private Action addAction, editAction, deleteAction, toggleAction, undoAction, clearAction, exportAction;

    public MainPanel(TaskManager manager, boolean enableReminders) {
        super(new BorderLayout());
        this.manager = manager;
        this.model = new TaskTableModel(() -> SwingUtilities.invokeLater(this::afterCheckboxToggle));

        createActions();
        menuBar = buildMenuBar();

        JPanel top = new JPanel(new BorderLayout());
        top.add(buildHeader(), BorderLayout.NORTH);
        JPanel bars = new JPanel(new BorderLayout());
        bars.add(buildButtonBar(), BorderLayout.NORTH);
        bars.add(buildFilterBar(), BorderLayout.CENTER);
        top.add(bars, BorderLayout.CENTER);

        add(top, BorderLayout.NORTH);
        add(buildTable(), BorderLayout.CENTER);
        add(buildStatusBar(), BorderLayout.SOUTH);

        messageTimer = new Timer(6000, e -> messageLabel.setText(" "));
        messageTimer.setRepeats(false);

        applyHeaderColors();
        reloadAll();
        updateActionStates();

        if (enableReminders) {
            Timer reminderTimer = new Timer(30_000, e -> checkReminders()); // check every 30 seconds
            reminderTimer.setInitialDelay(1500);
            reminderTimer.start();
        }
    }

    /** The menu bar (File / Edit / View / Help) - MainFrame installs it on the window. */
    JMenuBar getMenuBar() {
        return menuBar;
    }

    // =====================================================================
    //  UI construction
    // =====================================================================
    private void createActions() {
        int ctrl = InputEvent.CTRL_DOWN_MASK;
        addAction = action("Add Task", "Add a new task (Ctrl+N)",
                KeyStroke.getKeyStroke(KeyEvent.VK_N, ctrl), this::addTask);
        editAction = action("Edit Task", "Edit the selected task (Ctrl+E or Enter)",
                KeyStroke.getKeyStroke(KeyEvent.VK_E, ctrl), this::editSelected);
        deleteAction = action("Delete Task", "Delete the selected task (Delete key)",
                KeyStroke.getKeyStroke(KeyEvent.VK_DELETE, 0), this::deleteSelected);
        toggleAction = action("Mark Done", "Mark the selected task done / pending (Ctrl+D or Space)",
                KeyStroke.getKeyStroke(KeyEvent.VK_D, ctrl), this::toggleSelected);
        undoAction = action("Undo Delete", "Bring back the last deleted task (Ctrl+Z)",
                KeyStroke.getKeyStroke(KeyEvent.VK_Z, ctrl), this::undoDelete);
        clearAction = action("Clear Completed", "Remove all completed tasks",
                null, this::clearCompleted);
        exportAction = action("Export to CSV...", "Save all tasks in a CSV file (opens in Excel)",
                KeyStroke.getKeyStroke(KeyEvent.VK_S, ctrl), this::exportCsv);
    }

    private static Action action(String name, String tooltip, KeyStroke key, Runnable body) {
        AbstractAction a = new AbstractAction(name) {
            @Override public void actionPerformed(ActionEvent e) { body.run(); }
        };
        a.putValue(Action.SHORT_DESCRIPTION, tooltip);
        if (key != null) a.putValue(Action.ACCELERATOR_KEY, key);
        return a;
    }

    private JMenuBar buildMenuBar() {
        JMenuBar bar = new JMenuBar();

        JMenu file = new JMenu("File");
        file.add(new JMenuItem(exportAction));
        file.addSeparator();
        file.add(new JMenuItem(action("Exit", "Close the application", null, this::exitApplication)));

        JMenu edit = new JMenu("Edit");
        edit.add(new JMenuItem(addAction));
        edit.add(new JMenuItem(editAction));
        edit.add(new JMenuItem(deleteAction));
        edit.add(new JMenuItem(toggleAction));
        edit.addSeparator();
        edit.add(new JMenuItem(undoAction));
        edit.add(new JMenuItem(clearAction));

        JMenu view = new JMenu("View");
        darkMenuItem.addActionListener(e -> setDarkMode(darkMenuItem.isSelected()));
        view.add(darkMenuItem);
        view.add(new JMenuItem(action("Reset Filters", "Show all tasks again", null, this::resetFilters)));

        JMenu help = new JMenu("Help");
        help.add(new JMenuItem(action("Keyboard Shortcuts", null, null, this::showShortcuts)));
        help.add(new JMenuItem(action("About", null, null, this::showAbout)));

        bar.add(file);
        bar.add(edit);
        bar.add(view);
        bar.add(help);
        return bar;
    }

    private JPanel buildHeader() {
        JLabel title = new JLabel("My To-Do List");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 24f));
        title.setForeground(Color.WHITE);

        String today = LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, dd MMMM yyyy", Locale.ENGLISH));
        JLabel date = new JLabel(today);
        date.setForeground(new Color(220, 230, 250));

        JPanel text = new JPanel();
        text.setOpaque(false);
        text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));
        text.add(title);
        text.add(Box.createVerticalStrut(2));
        text.add(date);

        darkToggle.setToolTipText("Switch between light and dark theme");
        darkToggle.setFocusable(false);
        darkToggle.addActionListener(e -> setDarkMode(darkToggle.isSelected()));
        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 12));
        right.setOpaque(false);
        right.add(darkToggle);

        header.setBorder(BorderFactory.createEmptyBorder(10, 16, 10, 16));
        header.add(text, BorderLayout.WEST);
        header.add(right, BorderLayout.EAST);
        return header;
    }

    private JPanel buildButtonBar() {
        JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 8));
        bar.setBorder(BorderFactory.createEmptyBorder(2, 8, 0, 8));
        bar.add(new JButton(addAction));
        bar.add(new JButton(editAction));
        bar.add(new JButton(deleteAction));
        bar.add(new JButton(toggleAction));
        bar.add(Box.createHorizontalStrut(14));
        bar.add(new JButton(undoAction));
        bar.add(new JButton(clearAction));
        bar.add(new JButton(exportAction));
        return bar;
    }

    private JPanel buildFilterBar() {
        JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 6));
        bar.setBorder(BorderFactory.createEmptyBorder(0, 8, 4, 8));
        searchField.setToolTipText("Search in title, notes and category (Ctrl+F)");

        bar.add(new JLabel("Search:"));
        bar.add(searchField);
        bar.add(new JLabel("Status:"));
        bar.add(statusFilter);
        bar.add(new JLabel("Priority:"));
        bar.add(priorityFilter);
        bar.add(new JLabel("Category:"));
        bar.add(categoryFilter);
        bar.add(new JLabel("Sort by:"));
        bar.add(sortBox);

        searchField.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { refresh(); }
            @Override public void removeUpdate(DocumentEvent e) { refresh(); }
            @Override public void changedUpdate(DocumentEvent e) { refresh(); }
        });
        java.awt.event.ActionListener filterListener = e -> { if (!updatingFilters) refresh(); };
        statusFilter.addActionListener(filterListener);
        priorityFilter.addActionListener(filterListener);
        categoryFilter.addActionListener(filterListener);
        sortBox.addActionListener(filterListener);

        // Ctrl+F jumps to the search box
        getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
                .put(KeyStroke.getKeyStroke(KeyEvent.VK_F, InputEvent.CTRL_DOWN_MASK), "focusSearch");
        getActionMap().put("focusSearch", new AbstractAction() {
            @Override public void actionPerformed(ActionEvent e) { searchField.requestFocusInWindow(); }
        });
        return bar;
    }

    private JScrollPane buildTable() {
        table = new JTable(model) {
            /** Hovering over a row shows the notes of that task. */
            @Override
            public String getToolTipText(MouseEvent e) {
                int row = rowAtPoint(e.getPoint());
                if (row < 0) return null;
                String notes = model.getTask(row).getDescription();
                if (notes.trim().isEmpty()) return null;
                return "<html><body style='width: 260px'><b>Notes:</b><br>" + escapeHtml(notes) + "</body></html>";
            }
        };
        table.setFont(table.getFont().deriveFont(13f));
        table.setRowHeight(30);
        table.setShowGrid(false);
        table.setIntercellSpacing(new Dimension(0, 0));
        table.setFillsViewportHeight(true);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.getTableHeader().setReorderingAllowed(false);
        table.getTableHeader().setFont(table.getFont().deriveFont(Font.BOLD));

        TaskRenderer renderer = new TaskRenderer();
        for (int i = 1; i < model.getColumnCount(); i++) {
            table.getColumnModel().getColumn(i).setCellRenderer(renderer);
        }
        table.setDefaultRenderer(Boolean.class, new CheckRenderer());

        int[] widths = {55, 330, 120, 90, 170, 100};
        for (int i = 0; i < widths.length; i++) {
            table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        }
        table.getColumnModel().getColumn(0).setMaxWidth(70);

        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) updateActionStates();
        });

        // keyboard: Enter = edit, Space = toggle done, Delete = delete
        InputMap im = table.getInputMap(JComponent.WHEN_FOCUSED);
        im.put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "editTask");
        im.put(KeyStroke.getKeyStroke(KeyEvent.VK_SPACE, 0), "toggleTask");
        im.put(KeyStroke.getKeyStroke(KeyEvent.VK_DELETE, 0), "deleteTask");
        table.getActionMap().put("editTask", editAction);
        table.getActionMap().put("toggleTask", toggleAction);
        table.getActionMap().put("deleteTask", deleteAction);

        // double-click opens the edit dialog, right-click opens a small menu
        JPopupMenu popup = new JPopupMenu();
        popup.add(new JMenuItem(editAction));
        popup.add(new JMenuItem(toggleAction));
        popup.add(new JMenuItem(deleteAction));
        table.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                int row = table.rowAtPoint(e.getPoint());
                if (e.getClickCount() == 2 && SwingUtilities.isLeftMouseButton(e)
                        && row >= 0 && table.columnAtPoint(e.getPoint()) != 0) {
                    editSelected();
                }
            }
            @Override public void mousePressed(MouseEvent e) { showPopup(e); }
            @Override public void mouseReleased(MouseEvent e) { showPopup(e); }
            private void showPopup(MouseEvent e) {
                if (!e.isPopupTrigger()) return;
                int row = table.rowAtPoint(e.getPoint());
                if (row < 0) return;
                table.setRowSelectionInterval(row, row);
                popup.show(table, e.getX(), e.getY());
            }
        });

        JScrollPane scroll = new JScrollPane(table);
        scroll.setColumnHeaderView(table.getTableHeader()); // show the column headings
        scroll.setBorder(BorderFactory.createMatteBorder(1, 0, 1, 0, Color.GRAY));
        return scroll;
    }

    private JPanel buildStatusBar() {
        progressBar.setStringPainted(true);
        progressBar.setPreferredSize(new Dimension(260, 20));
        messageLabel.setPreferredSize(new Dimension(300, 20));

        JPanel bar = new JPanel(new BorderLayout(14, 0));
        bar.setBorder(BorderFactory.createEmptyBorder(7, 12, 8, 12));
        JPanel left = new JPanel(new BorderLayout(14, 0));
        left.add(statsLabel, BorderLayout.WEST);
        left.add(progressBar, BorderLayout.CENTER);
        bar.add(left, BorderLayout.CENTER);
        bar.add(messageLabel, BorderLayout.EAST);
        return bar;
    }

    // =====================================================================
    //  Showing data: filtering, sorting, statistics
    // =====================================================================
    /** Rebuilds the category drop-down (a new category may have appeared) and refreshes the table. */
    private void reloadAll() {
        Object previous = categoryFilter.getSelectedItem();
        updatingFilters = true;
        categoryFilter.removeAllItems();
        categoryFilter.addItem(ALL_CATEGORIES);
        for (String c : manager.getCategories()) categoryFilter.addItem(c);
        if (previous != null) categoryFilter.setSelectedItem(previous);
        updatingFilters = false;
        refresh();
    }

    /** Applies search + filters + sorting and updates the table and the status bar. */
    private void refresh() {
        List<Task> visible = new ArrayList<>();
        for (Task t : manager.getAll()) {
            if (matchesFilters(t)) visible.add(t);
        }
        visible.sort(buildComparator());

        Task keep = getSelectedTask();
        model.setTasks(visible);
        selectTask(keep);
        updateStats();
        updateActionStates();
    }

    private boolean matchesFilters(Task t) {
        String q = searchField.getText().trim().toLowerCase();
        if (!q.isEmpty()) {
            String text = (t.getTitle() + " " + t.getDescription() + " " + t.getCategory()).toLowerCase();
            if (!text.contains(q)) return false;
        }
        switch (String.valueOf(statusFilter.getSelectedItem())) {
            case "Pending":   if (t.isCompleted()) return false; break;
            case "Completed": if (!t.isCompleted()) return false; break;
            case "Overdue":   if (!t.isOverdue()) return false; break;
            default: break;
        }
        String p = String.valueOf(priorityFilter.getSelectedItem());
        if (!p.equals("All") && !t.getPriority().toString().equals(p)) return false;
        String c = String.valueOf(categoryFilter.getSelectedItem());
        if (!c.equals(ALL_CATEGORIES) && !c.equals("null") && !t.getCategory().equals(c)) return false;
        return true;
    }

    private Comparator<Task> buildComparator() {
        Comparator<Task> byDue = (a, b) -> {
            if (a.getDueDate() == null && b.getDueDate() == null) return 0;
            if (a.getDueDate() == null) return 1;   // tasks without a deadline go last
            if (b.getDueDate() == null) return -1;
            return a.getDueDate().compareTo(b.getDueDate());
        };
        Comparator<Task> byPriority = Comparator.comparingInt(t -> t.getPriority().getRank());

        Comparator<Task> chosen;
        switch (String.valueOf(sortBox.getSelectedItem())) {
            case "Priority":
                chosen = byPriority.thenComparing(byDue);
                break;
            case "Title (A-Z)":
                chosen = (a, b) -> a.getTitle().compareToIgnoreCase(b.getTitle());
                break;
            case "Newest first":
                chosen = (a, b) -> b.getCreatedAt().compareTo(a.getCreatedAt());
                break;
            default:
                chosen = byDue.thenComparing(byPriority);
        }
        // finished tasks always sink to the bottom of the list
        Comparator<Task> completedLast = (a, b) -> Boolean.compare(a.isCompleted(), b.isCompleted());
        return completedLast.thenComparing(chosen);
    }

    private void updateStats() {
        int total = manager.getTotalCount();
        int done = manager.getCompletedCount();
        int overdue = manager.getOverdueCount();
        String text = String.format("Total: %d    Pending: %d    Completed: %d    Overdue: %d",
                total, total - done, done, overdue);
        if (model.getRowCount() != total) {
            text += "    (showing " + model.getRowCount() + ")";
        }
        statsLabel.setText(text);

        int percent = total == 0 ? 0 : Math.round(100f * done / total);
        progressBar.setValue(percent);
        progressBar.setString(total == 0 ? "No tasks yet" : percent + "% completed (" + done + "/" + total + ")");
    }

    private void updateActionStates() {
        Task selected = getSelectedTask();
        boolean has = selected != null;
        editAction.setEnabled(has);
        deleteAction.setEnabled(has);
        toggleAction.setEnabled(has);
        toggleAction.putValue(Action.NAME, has && selected.isCompleted() ? "Mark Pending" : "Mark Done");
        undoAction.setEnabled(manager.canUndo());
        clearAction.setEnabled(manager.getCompletedCount() > 0);
    }

    private Task getSelectedTask() {
        int row = table.getSelectedRow();
        return row < 0 ? null : model.getTask(row);
    }

    private void selectTask(Task task) {
        if (task == null) return;
        int row = model.indexOf(task);
        if (row >= 0) {
            table.setRowSelectionInterval(row, row);
            table.scrollRectToVisible(table.getCellRect(row, 0, true));
        }
    }

    private void setMessage(String text) {
        messageLabel.setText(text);
        messageTimer.restart();
    }

    private void resetFilters() {
        updatingFilters = true;
        searchField.setText("");
        statusFilter.setSelectedIndex(0);
        priorityFilter.setSelectedIndex(0);
        categoryFilter.setSelectedIndex(0);
        sortBox.setSelectedIndex(0);
        updatingFilters = false;
        refresh();
    }

    // =====================================================================
    //  Actions
    // =====================================================================
    private void addTask() {
        Task task = TaskDialog.showDialog(SwingUtilities.getWindowAncestor(this), null, manager.getCategories());
        if (task == null) return;
        doAdd(task);
    }

    void doAdd(Task task) {
        manager.add(task);
        persist();
        reloadAll();
        selectTask(task);
        setMessage("Task added.");
    }

    private void editSelected() {
        Task task = getSelectedTask();
        if (task == null) {
            setMessage("Select a task first.");
            return;
        }
        if (TaskDialog.showDialog(SwingUtilities.getWindowAncestor(this), task, manager.getCategories()) == null) return;
        doEdit(task);
    }

    /** Called after the task object has been modified by the edit dialog. */
    void doEdit(Task task) {
        task.setReminded(false); // the due date may have changed
        persist();
        reloadAll();
        selectTask(task);
        setMessage("Task updated.");
    }

    private void deleteSelected() {
        Task task = getSelectedTask();
        if (task == null) {
            setMessage("Select a task first.");
            return;
        }
        int answer = JOptionPane.showConfirmDialog(this, deleteMessage(task),
                "Confirm Delete", JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);
        if (answer != JOptionPane.YES_OPTION) return;
        doDelete(task);
    }

    String deleteMessage(Task task) {
        return "Delete the task \"" + task.getTitle() + "\"?\nYou can bring it back with Undo Delete (Ctrl+Z).";
    }

    void doDelete(Task task) {
        manager.delete(task);
        persist();
        reloadAll();
        setMessage("Task deleted. Press Ctrl+Z to undo.");
    }

    void toggleSelected() {
        Task task = getSelectedTask();
        if (task == null) {
            setMessage("Select a task first.");
            return;
        }
        task.setCompleted(!task.isCompleted());
        persist();
        refresh();
        setMessage(task.isCompleted() ? "Task marked as completed." : "Task marked as pending.");
    }

    /** Runs after the user clicks the checkbox in the "Done" column. */
    private void afterCheckboxToggle() {
        persist();
        refresh();
    }

    void undoDelete() {
        Task task = manager.undoDelete();
        if (task == null) return;
        persist();
        reloadAll();
        selectTask(task);
        setMessage("Restored \"" + task.getTitle() + "\".");
    }

    private void clearCompleted() {
        int count = manager.getCompletedCount();
        if (count == 0) {
            setMessage("There are no completed tasks.");
            return;
        }
        int answer = JOptionPane.showConfirmDialog(this,
                "Permanently remove " + count + " completed task(s)?",
                "Clear Completed", JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);
        if (answer != JOptionPane.YES_OPTION) return;
        doClearCompleted();
    }

    void doClearCompleted() {
        int count = manager.getCompletedCount();
        manager.clearCompleted();
        persist();
        reloadAll();
        setMessage(count + " completed task(s) cleared.");
    }

    private void exportCsv() {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Export tasks to CSV");
        chooser.setSelectedFile(new File("tasks.csv"));
        chooser.setFileFilter(new FileNameExtensionFilter("CSV files (*.csv)", "csv"));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;

        File file = chooser.getSelectedFile();
        if (!file.getName().toLowerCase().endsWith(".csv")) {
            file = new File(file.getPath() + ".csv");
        }
        if (file.exists() && JOptionPane.showConfirmDialog(this,
                file.getName() + " already exists. Overwrite it?", "Confirm Overwrite",
                JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.YES_OPTION) {
            return;
        }
        doExport(file);
    }

    void doExport(File file) {
        try {
            manager.exportCsv(file);
            setMessage("Exported to " + file.getName());
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(this, "Could not export the tasks:\n" + ex.getMessage(),
                    "Export Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    /** Pops up a reminder for tasks that are due within 15 minutes or already overdue. */
    public void checkReminders() {
        List<Task> due = collectDueReminders();
        if (due.isEmpty()) return;
        JOptionPane.showMessageDialog(this, reminderMessage(due), "Task Reminder", JOptionPane.WARNING_MESSAGE);
        refresh();
    }

    /** Finds tasks that need a reminder and marks them as reminded so they are only shown once. */
    List<Task> collectDueReminders() {
        LocalDateTime limit = LocalDateTime.now().plusMinutes(15);
        List<Task> due = new ArrayList<>();
        for (Task t : manager.getAll()) {
            if (!t.isCompleted() && !t.isReminded() && t.getDueDate() != null && t.getDueDate().isBefore(limit)) {
                t.setReminded(true);
                due.add(t);
            }
        }
        return due;
    }

    String reminderMessage(List<Task> due) {
        StringBuilder sb = new StringBuilder("These tasks are due soon or overdue:\n\n");
        for (Task t : due) {
            sb.append("   \u2022 ").append(t.getTitle())
              .append("   (due ").append(t.getDueDate().format(TaskTableModel.DATE_FORMAT)).append(")\n");
        }
        return sb.toString();
    }

    private void persist() {
        try {
            manager.save();
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(this, "Could not save your tasks:\n" + ex.getMessage(),
                    "Save Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    void exitApplication() {
        persist(); // always save before closing
        Window window = SwingUtilities.getWindowAncestor(this);
        if (window != null) window.dispose();
        System.exit(0);
    }

    private void showShortcuts() {
        JOptionPane.showMessageDialog(this,
                "Ctrl+N   Add a new task\n"
              + "Ctrl+E / Enter   Edit the selected task\n"
              + "Delete   Delete the selected task\n"
              + "Ctrl+D / Space   Mark done or pending\n"
              + "Ctrl+Z   Undo the last delete\n"
              + "Ctrl+F   Go to the search box\n"
              + "Ctrl+S   Export to CSV\n"
              + "Double-click   Edit a task        Right-click   Task menu",
                "Keyboard Shortcuts", JOptionPane.INFORMATION_MESSAGE);
    }

    private void showAbout() {
        JOptionPane.showMessageDialog(this,
                "To-Do List Manager  v1.0\nA desktop application built with Java Swing.\n"
              + "Tasks are saved automatically in tasks.dat",
                "About", JOptionPane.INFORMATION_MESSAGE);
    }

    // =====================================================================
    //  Theme handling
    // =====================================================================
    void setDarkMode(boolean dark) {
        darkToggle.setSelected(dark);
        darkMenuItem.setSelected(dark);
        Theme.apply(dark);
        for (Window w : Window.getWindows()) {
            SwingUtilities.updateComponentTreeUI(w);
        }
        if (SwingUtilities.getWindowAncestor(this) == null) {
            SwingUtilities.updateComponentTreeUI(this); // not shown in a window (e.g. off-screen rendering)
            SwingUtilities.updateComponentTreeUI(menuBar);
        }
        applyHeaderColors();
        refresh();
    }

    private void applyHeaderColors() {
        header.setBackground(Theme.isDark() ? new Color(30, 41, 70) : new Color(37, 99, 235));
    }

    // =====================================================================
    //  Table cell renderers (colours, strike-through, zebra rows)
    // =====================================================================
    private static String escapeHtml(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\n", "<br>");
    }

    private static Color blend(Color a, Color b, double ratioOfA) {
        int r = (int) Math.round(a.getRed() * ratioOfA + b.getRed() * (1 - ratioOfA));
        int g = (int) Math.round(a.getGreen() * ratioOfA + b.getGreen() * (1 - ratioOfA));
        int bl = (int) Math.round(a.getBlue() * ratioOfA + b.getBlue() * (1 - ratioOfA));
        return new Color(r, g, bl);
    }

    /** Background for a row: selection colour, or alternating light/dark stripes. */
    private static Color rowBackground(JTable tbl, int row, boolean selected) {
        if (selected) return tbl.getSelectionBackground();
        Color base = tbl.getBackground();
        if (row % 2 == 0) return base;
        boolean light = (base.getRed() + base.getGreen() + base.getBlue()) / 3 > 128;
        return light ? blend(Color.BLACK, base, 0.04) : blend(Color.WHITE, base, 0.05);
    }

    private class TaskRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable tbl, Object value, boolean selected,
                                                       boolean focus, int row, int col) {
            super.getTableCellRendererComponent(tbl, value, selected, false, row, col);
            Task task = model.getTask(row);

            setBorder(BorderFactory.createEmptyBorder(0, 10, 0, 10));
            setHorizontalAlignment(col == 1 ? SwingConstants.LEFT : SwingConstants.CENTER);
            setFont(col == 3 ? tbl.getFont().deriveFont(Font.BOLD) : tbl.getFont());

            Color bg = rowBackground(tbl, row, selected);
            Color fg = selected ? tbl.getSelectionForeground() : tbl.getForeground();
            if (!selected) {
                if (task.isCompleted()) {
                    fg = Color.GRAY;
                } else if (task.isOverdue() && (col == 1 || col == 4 || col == 5)) {
                    fg = Theme.isDark() ? new Color(255, 120, 120) : new Color(200, 30, 30);
                }
                if (col == 3) { // priority cell gets a tinted background
                    double strength = task.isCompleted() ? 0.12 : (Theme.isDark() ? 0.40 : 0.35);
                    bg = blend(task.getPriority().getColor(), tbl.getBackground(), strength);
                }
            }
            setBackground(bg);
            setForeground(fg);

            if (col == 1 && task.isCompleted()) {
                setText("<html><strike>" + escapeHtml(String.valueOf(value)) + "</strike></html>");
            }
            return this;
        }
    }

    private static class CheckRenderer extends JCheckBox implements TableCellRenderer {
        CheckRenderer() {
            setHorizontalAlignment(SwingConstants.CENTER);
            setBorderPainted(false);
        }

        @Override
        public Component getTableCellRendererComponent(JTable tbl, Object value, boolean selected,
                                                       boolean focus, int row, int col) {
            setOpaque(true);
            setSelected(Boolean.TRUE.equals(value));
            setBackground(rowBackground(tbl, row, selected));
            setForeground(selected ? tbl.getSelectionForeground() : tbl.getForeground());
            return this;
        }
    }
}

// ======================================================================

/**
 * The form used for both "Add Task" and "Edit Task" (title, notes, category, priority, due date).
 * TaskDialog puts this panel inside a pop-up window.
 */
class TaskForm extends JPanel {
    final JTextField titleField = new JTextField(26);
    final JTextArea notesArea = new JTextArea(4, 26);
    final JComboBox<String> categoryBox;
    final JComboBox<Priority> priorityBox = new JComboBox<>(Priority.values());
    final JCheckBox dueCheck = new JCheckBox("Set due date and time");
    final JSpinner dueSpinner;

    private final Task existing;   // null when adding a new task
    private final Runnable closeAction; // closes the window that contains the form
    private Task result;           // the new / updated task (null if cancelled)

    public TaskForm(Task existing, Collection<String> categories, Runnable closeAction) {
        super(new BorderLayout());
        this.existing = existing;
        this.closeAction = closeAction;

        // category drop-down: some defaults + every category already used (user can also type a new one)
        LinkedHashSet<String> names = new LinkedHashSet<>(
                Arrays.asList("Work", "Study", "Personal", "Shopping", "Health", "Other"));
        names.addAll(categories);
        categoryBox = new JComboBox<>(names.toArray(new String[0]));
        categoryBox.setEditable(true);

        // due date spinner (date + time, changes in steps of 1 minute)
        Date initial = new Date(System.currentTimeMillis() + 60L * 60 * 1000);
        if (existing != null && existing.getDueDate() != null) {
            initial = Date.from(existing.getDueDate().atZone(ZoneId.systemDefault()).toInstant());
        }
        dueSpinner = new JSpinner(new SpinnerDateModel(initial, null, null, Calendar.MINUTE));
        dueSpinner.setEditor(new JSpinner.DateEditor(dueSpinner, "dd-MM-yyyy HH:mm"));

        notesArea.setLineWrap(true);
        notesArea.setWrapStyleWord(true);

        // fill the form when editing
        if (existing != null) {
            titleField.setText(existing.getTitle());
            notesArea.setText(existing.getDescription());
            categoryBox.setSelectedItem(existing.getCategory());
            priorityBox.setSelectedItem(existing.getPriority());
            dueCheck.setSelected(existing.getDueDate() != null);
        } else {
            priorityBox.setSelectedItem(Priority.MEDIUM);
        }
        dueSpinner.setEnabled(dueCheck.isSelected());
        dueCheck.addActionListener(e -> dueSpinner.setEnabled(dueCheck.isSelected()));

        buildLayout();
    }

    /** The task created / updated by the form, or null if the user cancelled. */
    Task getResult() {
        return result;
    }

    private void buildLayout() {
        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(BorderFactory.createEmptyBorder(14, 16, 6, 16));
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(5, 4, 5, 4);
        c.anchor = GridBagConstraints.WEST;
        c.fill = GridBagConstraints.HORIZONTAL;

        addRow(form, c, 0, "Title *", titleField);
        addRow(form, c, 1, "Notes", new JScrollPane(notesArea));
        addRow(form, c, 2, "Category", categoryBox);
        addRow(form, c, 3, "Priority", priorityBox);
        addRow(form, c, 4, "Due", dueCheck);
        addRow(form, c, 5, "", dueSpinner);

        JButton saveButton = new JButton("Save");
        JButton cancelButton = new JButton("Cancel");
        saveButton.addActionListener(e -> onSave());
        cancelButton.addActionListener(e -> closeAction.run());

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 8));
        buttons.setBorder(BorderFactory.createEmptyBorder(0, 8, 6, 12));
        buttons.add(saveButton);
        buttons.add(cancelButton);

        add(form, BorderLayout.CENTER);
        add(buttons, BorderLayout.SOUTH);

        // Esc = cancel (works while the form is inside a window)
        getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "cancelForm");
        getActionMap().put("cancelForm", new javax.swing.AbstractAction() {
            @Override public void actionPerformed(java.awt.event.ActionEvent e) { closeAction.run(); }
        });
        this.saveButton = saveButton;
    }

    JButton saveButton;

    /** Makes Enter trigger "Save" once the form is shown in a window. */
    void installDefaultButton() {
        if (getRootPane() != null) getRootPane().setDefaultButton(saveButton);
    }

    private void addRow(JPanel form, GridBagConstraints c, int row, String label, JComponent field) {
        c.gridy = row;
        c.gridx = 0;
        c.weightx = 0;
        form.add(new JLabel(label), c);
        c.gridx = 1;
        c.weightx = 1;
        form.add(field, c);
    }

    /** Called by the Save button: validate, then build/update the task and close the window. */
    private void onSave() {
        String error = validationError();
        if (error != null) {
            JOptionPane.showMessageDialog(this, error, "Invalid Input", JOptionPane.WARNING_MESSAGE);
            return;
        }
        result = applyToTask();
        closeAction.run();
    }

    /** Checks the form. Returns a message describing the problem, or null if everything is valid. */
    String validationError() {
        String title = titleField.getText().trim();
        if (title.isEmpty()) {
            return "The title cannot be empty.";
        }
        if (title.length() > 80) {
            return "The title is too long (maximum 80 characters).";
        }
        if (dueCheck.isSelected()) {
            try {
                dueSpinner.commitEdit(); // make sure typed text is accepted
            } catch (ParseException ex) {
                return "Please enter the due date as dd-MM-yyyy HH:mm";
            }
            LocalDateTime due = selectedDueDate();
            boolean dueChanged = existing == null || !due.equals(existing.getDueDate());
            if (dueChanged && due.isBefore(LocalDateTime.now())) {
                return "The due date and time cannot be in the past.";
            }
        }
        return null;
    }

    private LocalDateTime selectedDueDate() {
        Date picked = (Date) dueSpinner.getValue();
        return LocalDateTime.ofInstant(picked.toInstant(), ZoneId.systemDefault())
                .truncatedTo(ChronoUnit.MINUTES);
    }

    /** Creates a new Task (add) or updates the existing one (edit) from the form values. */
    Task applyToTask() {
        String title = titleField.getText().trim();
        String category = String.valueOf(categoryBox.getEditor().getItem()).trim();
        if (category.isEmpty()) category = "General";
        Priority priority = (Priority) priorityBox.getSelectedItem();
        String notes = notesArea.getText().trim();
        LocalDateTime due = dueCheck.isSelected() ? selectedDueDate() : null;

        if (existing == null) {
            return new Task(title, notes, category, priority, due);
        }
        existing.setTitle(title);
        existing.setDescription(notes);
        existing.setCategory(category);
        existing.setPriority(priority);
        existing.setDueDate(due);
        return existing;
    }
}

// ======================================================================

/**
 * Modal pop-up window that shows a TaskForm.
 * Used for both "Add Task" and "Edit Task".
 */
class TaskDialog {
    private TaskDialog() { }

    /**
     * Shows the dialog and waits until it is closed.
     * @param existing the task to edit, or null to create a new one
     * @return the new / updated task, or null if the user cancelled
     */
    public static Task showDialog(Window parent, Task existing, Collection<String> categories) {
        JDialog dialog = new JDialog(parent, existing == null ? "Add New Task" : "Edit Task",
                JDialog.DEFAULT_MODALITY_TYPE);
        TaskForm form = new TaskForm(existing, categories, dialog::dispose);
        dialog.setContentPane(form);
        form.installDefaultButton();
        dialog.pack();
        dialog.setResizable(false);
        dialog.setLocationRelativeTo(parent);
        dialog.setVisible(true); // blocks here because the dialog is modal
        return form.getResult();
    }
}

// ======================================================================

/**
 * Connects the list of tasks to the JTable.
 * The table only shows the tasks that pass the current search / filter.
 */
class TaskTableModel extends AbstractTableModel {
    public static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm", Locale.ENGLISH);

    private static final String[] COLUMNS = {"Done", "Title", "Category", "Priority", "Due Date", "Status"};

    private List<Task> rows = new ArrayList<>();
    private final Runnable onToggle; // called when the user ticks / unticks a checkbox

    public TaskTableModel(Runnable onToggle) {
        this.onToggle = onToggle;
    }

    public void setTasks(List<Task> tasks) {
        this.rows = new ArrayList<>(tasks);
        fireTableDataChanged();
    }

    public Task getTask(int row) {
        return rows.get(row);
    }

    public int indexOf(Task task) {
        return rows.indexOf(task);
    }

    @Override public int getRowCount() { return rows.size(); }

    @Override public int getColumnCount() { return COLUMNS.length; }

    @Override public String getColumnName(int column) { return COLUMNS[column]; }

    @Override
    public Class<?> getColumnClass(int column) {
        return column == 0 ? Boolean.class : String.class;
    }

    /** Only the "Done" checkbox can be edited directly in the table. */
    @Override
    public boolean isCellEditable(int row, int column) {
        return column == 0;
    }

    @Override
    public Object getValueAt(int row, int column) {
        Task t = rows.get(row);
        switch (column) {
            case 0: return t.isCompleted();
            case 1: return t.getTitle();
            case 2: return t.getCategory();
            case 3: return t.getPriority().toString();
            case 4: return t.getDueDate() == null ? "-" : t.getDueDate().format(DATE_FORMAT);
            default: return t.getStatus();
        }
    }

    @Override
    public void setValueAt(Object value, int row, int column) {
        if (column == 0) {
            rows.get(row).setCompleted((Boolean) value);
            fireTableRowsUpdated(row, row);
            onToggle.run();
        }
    }
}

// ======================================================================

/**
 * Business-logic class. It owns the list of tasks and knows how to
 * add / delete / undo / count / save / load / export them.
 * (It contains no GUI code, which keeps the program easy to understand and test.)
 */
class TaskManager {
    private List<Task> tasks = new ArrayList<>();
    private final Deque<Task> recentlyDeleted = new ArrayDeque<>(); // used for "Undo Delete"
    private final File dataFile;

    public TaskManager(File dataFile) {
        this.dataFile = dataFile;
    }

    // ---------- basic operations ----------
    public List<Task> getAll() {
        return new ArrayList<>(tasks);
    }

    public void add(Task task) {
        tasks.add(task);
    }

    public void delete(Task task) {
        if (tasks.remove(task)) {
            recentlyDeleted.push(task);
        }
    }

    public boolean canUndo() {
        return !recentlyDeleted.isEmpty();
    }

    /** Brings back the most recently deleted task (or returns null if there is none). */
    public Task undoDelete() {
        if (recentlyDeleted.isEmpty()) return null;
        Task task = recentlyDeleted.pop();
        tasks.add(task);
        return task;
    }

    /** Removes every completed task and returns how many were removed. */
    public int clearCompleted() {
        int before = tasks.size();
        tasks.removeIf(Task::isCompleted);
        return before - tasks.size();
    }

    // ---------- statistics ----------
    public int getTotalCount() { return tasks.size(); }

    public int getCompletedCount() {
        int n = 0;
        for (Task t : tasks) if (t.isCompleted()) n++;
        return n;
    }

    public int getOverdueCount() {
        int n = 0;
        for (Task t : tasks) if (t.isOverdue()) n++;
        return n;
    }

    /** All category names currently in use, sorted alphabetically. */
    public SortedSet<String> getCategories() {
        SortedSet<String> set = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (Task t : tasks) set.add(t.getCategory());
        return set;
    }

    // ---------- file handling ----------
    /** Loads tasks from the data file (does nothing if the file does not exist yet). */
    @SuppressWarnings("unchecked")
    public void load() {
        if (!dataFile.exists()) return;
        try (ObjectInputStream in = new ObjectInputStream(
                new BufferedInputStream(new FileInputStream(dataFile)))) {
            Object data = in.readObject();
            if (data instanceof List) {
                tasks = new ArrayList<>((List<Task>) data);
            }
        } catch (IOException | ClassNotFoundException e) {
            System.err.println("Could not load saved tasks: " + e.getMessage());
        }
    }

    /** Saves all tasks to the data file using Java serialization. */
    public void save() throws IOException {
        File temp = new File(dataFile.getPath() + ".tmp");
        try (ObjectOutputStream out = new ObjectOutputStream(
                new BufferedOutputStream(new FileOutputStream(temp)))) {
            out.writeObject(new ArrayList<>(tasks));
        }
        Files.move(temp.toPath(), dataFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
    }

    /** Writes all tasks to a CSV file that can be opened in Excel. */
    public void exportCsv(File file) throws IOException {
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ENGLISH);
        try (BufferedWriter w = new BufferedWriter(
                new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8))) {
            w.write('\uFEFF'); // byte-order mark so Excel reads UTF-8 correctly
            w.write("Title,Notes,Category,Priority,Due Date,Status,Created");
            w.newLine();
            for (Task t : tasks) {
                w.write(csv(t.getTitle()) + "," + csv(t.getDescription()) + ","
                        + csv(t.getCategory()) + "," + csv(t.getPriority().toString()) + ","
                        + csv(t.getDueDate() == null ? "" : t.getDueDate().format(fmt)) + ","
                        + csv(t.getStatus()) + "," + csv(t.getCreatedAt().format(fmt)));
                w.newLine();
            }
        }
    }

    /** Wraps a value in quotes and escapes inner quotes so commas/newlines don't break the CSV. */
    private static String csv(String value) {
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }
}

// ======================================================================

/**
 * Model class - represents a single to-do item.
 * Implements Serializable so the whole task list can be saved to a file.
 */
class Task implements Serializable {
    private static final long serialVersionUID = 1L;

    private String title;
    private String description;       // notes
    private String category;
    private Priority priority;
    private LocalDateTime dueDate;     // null means "no deadline"
    private boolean completed;
    private final LocalDateTime createdAt;
    private transient boolean reminded; // not saved to file - reset each time the app starts

    public Task(String title, String description, String category,
                Priority priority, LocalDateTime dueDate) {
        this.title = title;
        this.description = description == null ? "" : description;
        this.category = (category == null || category.trim().isEmpty()) ? "General" : category;
        this.priority = priority == null ? Priority.MEDIUM : priority;
        this.dueDate = dueDate;
        this.createdAt = LocalDateTime.now();
    }

    // ---------- getters and setters ----------
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getDescription() { return description; }
    public void setDescription(String description) {
        this.description = description == null ? "" : description;
    }

    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }

    public Priority getPriority() { return priority; }
    public void setPriority(Priority priority) { this.priority = priority; }

    public LocalDateTime getDueDate() { return dueDate; }
    public void setDueDate(LocalDateTime dueDate) { this.dueDate = dueDate; }

    public boolean isCompleted() { return completed; }
    public void setCompleted(boolean completed) { this.completed = completed; }

    public LocalDateTime getCreatedAt() { return createdAt; }

    public boolean isReminded() { return reminded; }
    public void setReminded(boolean reminded) { this.reminded = reminded; }

    /** A task is overdue when it is not finished and its due date has already passed. */
    public boolean isOverdue() {
        return !completed && dueDate != null && dueDate.isBefore(LocalDateTime.now());
    }

    /** Text shown in the "Status" column and in the CSV export. */
    public String getStatus() {
        if (completed) return "Completed";
        return isOverdue() ? "Overdue" : "Pending";
    }
}

// ======================================================================

/**
 * Priority levels for a task.
 * Each level has a display name, a colour (used in the table) and a rank (used for sorting).
 */
enum Priority {
    HIGH("High", new Color(220, 70, 70), 0),
    MEDIUM("Medium", new Color(240, 165, 40), 1),
    LOW("Low", new Color(70, 175, 100), 2);

    private final String label;
    private final Color color;
    private final int rank;

    Priority(String label, Color color, int rank) {
        this.label = label;
        this.color = color;
        this.rank = rank;
    }

    public Color getColor() {
        return color;
    }

    /** 0 = most important. Used when sorting by priority. */
    public int getRank() {
        return rank;
    }

    @Override
    public String toString() {
        return label;
    }
}

// ======================================================================

/** Switches the whole application between a light and a dark colour scheme. */
final class Theme {
    private Theme() { }

    /** Dark colour palette for the Metal look-and-feel. */
    private static class DarkTheme extends OceanTheme {
        @Override public String getName() { return "Dark"; }
        @Override protected ColorUIResource getPrimary1() { return new ColorUIResource(110, 145, 210); }
        @Override protected ColorUIResource getPrimary2() { return new ColorUIResource(74, 108, 168); }
        @Override protected ColorUIResource getPrimary3() { return new ColorUIResource(62, 92, 146); }
        @Override protected ColorUIResource getSecondary1() { return new ColorUIResource(140, 148, 160); }
        @Override protected ColorUIResource getSecondary2() { return new ColorUIResource(95, 100, 110); }
        @Override protected ColorUIResource getSecondary3() { return new ColorUIResource(52, 55, 62); }
        @Override protected ColorUIResource getBlack() { return new ColorUIResource(232, 234, 240); } // text
        @Override protected ColorUIResource getWhite() { return new ColorUIResource(34, 36, 42); }    // backgrounds

        // The Ocean theme hard-codes its text colours, so they must be overridden as well
        private final ColorUIResource text = new ColorUIResource(232, 234, 240);
        @Override public ColorUIResource getControlTextColor() { return text; }
        @Override public ColorUIResource getUserTextColor() { return text; }
        @Override public ColorUIResource getSystemTextColor() { return text; }
        @Override public ColorUIResource getMenuForeground() { return text; }
        @Override public ColorUIResource getMenuSelectedForeground() { return text; }
        @Override public ColorUIResource getHighlightedTextColor() { return text; }
        @Override public ColorUIResource getInactiveControlTextColor() { return new ColorUIResource(125, 130, 140); }
        @Override public ColorUIResource getInactiveSystemTextColor() { return new ColorUIResource(125, 130, 140); }
    }

    static boolean isDark() {
        return MetalLookAndFeel.getCurrentTheme() instanceof DarkTheme;
    }

    // Keys we wrote with UIManager.put(). Those values survive a look-and-feel change,
    // so they must be removed before the next theme is applied.
    private static final java.util.List<Object> overriddenKeys = new java.util.ArrayList<>();

    static void apply(boolean dark) {
        for (Object key : overriddenKeys) {
            UIManager.put(key, null); // null removes our override again
        }
        overriddenKeys.clear();

        MetalLookAndFeel.setCurrentTheme(dark ? new DarkTheme() : new OceanTheme());
        try {
            UIManager.setLookAndFeel(new MetalLookAndFeel());
        } catch (UnsupportedLookAndFeelException e) {
            e.printStackTrace();
        }
        if (dark) {
            // buttons, check boxes, scroll bars ... use gradients with hard-coded light colours
            java.util.List<Object> darkGradient = java.util.Arrays.asList(
                    (Object) 0.3f, 0.0f, new ColorUIResource(84, 88, 98),
                    new ColorUIResource(62, 66, 74), new ColorUIResource(50, 53, 60));
            for (Object key : Collections.list(UIManager.getDefaults().keys())) {
                if (String.valueOf(key).toLowerCase().contains("gradient")
                        && UIManager.get(key) instanceof java.util.List) {
                    UIManager.put(key, darkGradient);
                    overriddenKeys.add(key);
                }
            }
        }
        // make all fonts one point bigger for readability
        for (Object key : Collections.list(UIManager.getDefaults().keys())) {
            Object value = UIManager.get(key);
            if (value instanceof FontUIResource) {
                Font f = (Font) value;
                UIManager.put(key, new FontUIResource(f.deriveFont(f.getSize2D() + 1f)));
                overriddenKeys.add(key);
            }
        }
    }
}
