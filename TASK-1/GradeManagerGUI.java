import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.RowFilter;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableModel;
import javax.swing.table.TableRowSorter;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Java Swing desktop GUI for the Academic Grade Management System.
 * Supports role-based login (Admin/Teacher), SQLite auto-saving, course credits,
 * weighted GPA analytics, grade distribution visualization, and CSV import/export.
 */
public class GradeManagerGUI extends JFrame {
    private static final Color PRIMARY_BG = new Color(24, 52, 94);
    private static final Color ACCENT_BLUE = new Color(37, 99, 235);
    private static final Color SURFACE_BG = new Color(248, 250, 252);
    private static final Color CARD_BG = Color.WHITE;
    private static final Color CARD_BORDER = new Color(226, 232, 240);

    private final GradeManager manager;

    // Header controls
    private JLabel userBadgeLabel;
    private JLabel dbStatusLabel;
    private JTabbedPane tabbedPane;

    // Cohort & Marks tab
    private DefaultTableModel studentTableModel;
    private JTable studentTable;
    private TableRowSorter<TableModel> studentRowSorter;
    private JTextField searchField;
    private JLabel cohortStatusBar;
    private JButton addStudentBtn;
    private JButton deleteStudentBtn;
    private JButton recordMarksBtn;
    private JButton viewTranscriptBtn;
    private JButton importCsvBtn;
    private JButton exportCsvBtn;

    // Courses & Credits tab
    private DefaultTableModel courseTableModel;
    private JTable courseTable;
    private JTextField courseNameField;
    private JTextField courseCreditsField;
    private JButton saveCourseBtn;

    // Analytics tab
    private JLabel kpiStudentsVal;
    private JLabel kpiAvgVal;
    private JLabel kpiMedianVal;
    private JLabel kpiStdDevVal;
    private JLabel kpiGpaVal;
    private JLabel kpiPassRateVal;
    private GradeDistributionPanel distributionPanel;
    private DefaultTableModel rankingTableModel;

    // Report Cards tab
    private JComboBox<String> reportSelector;
    private JTextArea reportPreviewArea;

    // Users tab (Admin only)
    private JPanel usersTabPanel;
    private DefaultTableModel userTableModel;
    private JTextField newUsernameField;
    private JTextField newDisplayNameField;
    private JPasswordField newPasswordField;
    private JComboBox<User.Role> newRoleCombo;

    /**
     * Launches the Swing UI on the Event Dispatch Thread after authenticating the user.
     *
     * @param manager initialized GradeManager service
     */
    public static void launch(GradeManager manager) {
        SwingUtilities.invokeLater(() -> {
            installLookAndFeel();
            if (!showLoginDialog(null, manager, true)) {
                System.exit(0);
                return;
            }
            GradeManagerGUI frame = new GradeManagerGUI(manager);
            frame.setVisible(true);
        });
    }

    public static void main(String[] args) {
        GradeManager.main(new String[0]);
    }

    private static void installLookAndFeel() {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {
            // Fall back to default Swing L&F if system L&F is unavailable.
        }
    }

    private GradeManagerGUI(GradeManager manager) {
        super("Academic Grade Management System");
        this.manager = manager;
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setMinimumSize(new Dimension(1080, 680));
        setSize(1200, 760);
        setLocationRelativeTo(null);
        getContentPane().setBackground(SURFACE_BG);
        setLayout(new BorderLayout(0, 0));

        add(buildHeaderPanel(), BorderLayout.NORTH);
        tabbedPane = new JTabbedPane();
        tabbedPane.setFont(new Font("SansSerif", Font.BOLD, 13));
        tabbedPane.addTab("Students & Grades", buildStudentsTab());
        tabbedPane.addTab("Courses & Credits", buildCoursesTab());
        tabbedPane.addTab("Analytics & Distribution", buildAnalyticsTab());
        tabbedPane.addTab("Report Cards", buildReportCardsTab());
        usersTabPanel = buildUsersTab();
        add(tabbedPane, BorderLayout.CENTER);

        refreshAllViews();
    }

    private JPanel buildHeaderPanel() {
        JPanel header = new JPanel(new BorderLayout(16, 8));
        header.setBackground(PRIMARY_BG);
        header.setBorder(new EmptyBorder(12, 18, 12, 18));

        JPanel titleGroup = new JPanel();
        titleGroup.setOpaque(false);
        titleGroup.setLayout(new BoxLayout(titleGroup, BoxLayout.Y_AXIS));

        JLabel title = new JLabel("Academic Grade Management System");
        title.setForeground(Color.WHITE);
        title.setFont(new Font("SansSerif", Font.BOLD, 20));

        dbStatusLabel = new JLabel("SQLite Auto-Save: " + manager.getDatabasePath().getFileName());
        dbStatusLabel.setForeground(new Color(191, 219, 254));
        dbStatusLabel.setFont(new Font("SansSerif", Font.PLAIN, 12));

        titleGroup.add(title);
        titleGroup.add(Box.createVerticalStrut(2));
        titleGroup.add(dbStatusLabel);

        JPanel rightGroup = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 4));
        rightGroup.setOpaque(false);

        userBadgeLabel = new JLabel();
        userBadgeLabel.setForeground(Color.WHITE);
        userBadgeLabel.setFont(new Font("SansSerif", Font.BOLD, 13));

        JButton switchUserBtn = new JButton("Switch User / Logout");
        switchUserBtn.setFocusPainted(false);
        switchUserBtn.addActionListener(e -> handleSwitchUser());

        rightGroup.add(userBadgeLabel);
        rightGroup.add(switchUserBtn);

        header.add(titleGroup, BorderLayout.WEST);
        header.add(rightGroup, BorderLayout.EAST);
        return header;
    }

    private JPanel buildStudentsTab() {
        JPanel panel = new JPanel(new BorderLayout(10, 10));
        panel.setBackground(SURFACE_BG);
        panel.setBorder(new EmptyBorder(12, 12, 12, 12));

        JPanel topBar = new JPanel(new BorderLayout(10, 8));
        topBar.setOpaque(false);

        JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        toolbar.setOpaque(false);

        addStudentBtn = new JButton("Add Student");
        deleteStudentBtn = new JButton("Delete Student");
        recordMarksBtn = new JButton("Record / Update Marks");
        viewTranscriptBtn = new JButton("View Report Card");
        importCsvBtn = new JButton("Import CSV...");
        exportCsvBtn = new JButton("Export Report CSV...");

        addStudentBtn.addActionListener(e -> handleAddStudentDialog());
        deleteStudentBtn.addActionListener(e -> handleDeleteSelectedStudent());
        recordMarksBtn.addActionListener(e -> handleRecordMarksDialog());
        viewTranscriptBtn.addActionListener(e -> handleViewSelectedTranscript());
        importCsvBtn.addActionListener(e -> handleImportCsv());
        exportCsvBtn.addActionListener(e -> handleExportCsv());

        toolbar.add(addStudentBtn);
        toolbar.add(deleteStudentBtn);
        toolbar.add(recordMarksBtn);
        toolbar.add(viewTranscriptBtn);
        toolbar.add(importCsvBtn);
        toolbar.add(exportCsvBtn);

        JPanel searchPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 4));
        searchPanel.setOpaque(false);
        searchPanel.add(new JLabel("Search (ID/Name):"));
        searchField = new JTextField(16);
        searchField.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                applyStudentSearchFilter();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                applyStudentSearchFilter();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                applyStudentSearchFilter();
            }
        });
        searchPanel.add(searchField);

        topBar.add(toolbar, BorderLayout.WEST);
        topBar.add(searchPanel, BorderLayout.EAST);

        studentTableModel = new DefaultTableModel() {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        studentTable = new JTable(studentTableModel);
        studentTable.setRowHeight(26);
        studentTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        studentTable.getTableHeader().setFont(new Font("SansSerif", Font.BOLD, 12));
        studentTable.setFont(new Font("SansSerif", Font.PLAIN, 12));
        studentRowSorter = new TableRowSorter<>(studentTableModel);
        studentTable.setRowSorter(studentRowSorter);
        studentTable.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && studentTable.getSelectedRow() >= 0) {
                    handleViewSelectedTranscript();
                }
            }
        });

        cohortStatusBar = new JLabel("Ready.");
        cohortStatusBar.setFont(new Font("SansSerif", Font.BOLD, 12));
        cohortStatusBar.setBorder(new EmptyBorder(6, 4, 2, 4));

        panel.add(topBar, BorderLayout.NORTH);
        panel.add(new JScrollPane(studentTable), BorderLayout.CENTER);
        panel.add(cohortStatusBar, BorderLayout.SOUTH);
        return panel;
    }

    private JPanel buildCoursesTab() {
        JPanel panel = new JPanel(new BorderLayout(10, 10));
        panel.setBackground(SURFACE_BG);
        panel.setBorder(new EmptyBorder(12, 12, 12, 12));

        courseTableModel = new DefaultTableModel(
                new String[]{
                        "Course", "Credits", "Graded", "Average", "Median", "Std Dev", "Min", "Max", "Pass Rate"
                }, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        courseTable = new JTable(courseTableModel);
        courseTable.setRowHeight(26);
        courseTable.getTableHeader().setFont(new Font("SansSerif", Font.BOLD, 12));
        courseTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && courseTable.getSelectedRow() >= 0) {
                int row = courseTable.getSelectedRow();
                courseNameField.setText(String.valueOf(courseTableModel.getValueAt(row, 0)));
                courseCreditsField.setText(String.valueOf(courseTableModel.getValueAt(row, 1)));
            }
        });

        JPanel editPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 8));
        editPanel.setBackground(CARD_BG);
        editPanel.setBorder(BorderFactory.createTitledBorder("Manage Course Credit Weights (Admin Only)"));

        courseNameField = new JTextField(18);
        courseCreditsField = new JTextField("3.0", 6);
        saveCourseBtn = new JButton("Save Course Credits");
        saveCourseBtn.addActionListener(e -> handleSaveCourseCredits());

        editPanel.add(new JLabel("Course Name:"));
        editPanel.add(courseNameField);
        editPanel.add(new JLabel("Credit Hours (0.5 - 20.0):"));
        editPanel.add(courseCreditsField);
        editPanel.add(saveCourseBtn);

        panel.add(new JScrollPane(courseTable), BorderLayout.CENTER);
        panel.add(editPanel, BorderLayout.SOUTH);
        return panel;
    }

    private JPanel buildAnalyticsTab() {
        JPanel panel = new JPanel(new BorderLayout(12, 12));
        panel.setBackground(SURFACE_BG);
        panel.setBorder(new EmptyBorder(12, 12, 12, 12));

        JPanel kpiGrid = new JPanel(new GridLayout(1, 6, 10, 10));
        kpiGrid.setOpaque(false);

        kpiStudentsVal = createKpiValueLabel();
        kpiAvgVal = createKpiValueLabel();
        kpiMedianVal = createKpiValueLabel();
        kpiStdDevVal = createKpiValueLabel();
        kpiGpaVal = createKpiValueLabel();
        kpiPassRateVal = createKpiValueLabel();

        kpiGrid.add(wrapKpiCard("Students (Graded)", kpiStudentsVal));
        kpiGrid.add(wrapKpiCard("Class Average", kpiAvgVal));
        kpiGrid.add(wrapKpiCard("Class Median", kpiMedianVal));
        kpiGrid.add(wrapKpiCard("Std Deviation", kpiStdDevVal));
        kpiGrid.add(wrapKpiCard("Mean Weighted GPA", kpiGpaVal));
        kpiGrid.add(wrapKpiCard("Pass Rate (>=60%)", kpiPassRateVal));

        JPanel centerSplit = new JPanel(new GridLayout(1, 2, 12, 12));
        centerSplit.setOpaque(false);

        distributionPanel = new GradeDistributionPanel();
        distributionPanel.setBackground(CARD_BG);
        distributionPanel.setBorder(BorderFactory.createTitledBorder("Letter Grade Distribution"));

        rankingTableModel = new DefaultTableModel(
                new String[]{"Rank", "ID", "Student Name", "Credits", "Avg (%)", "W-GPA", "Standing"}, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        JTable rankingTable = new JTable(rankingTableModel);
        rankingTable.setRowHeight(25);
        rankingTable.getTableHeader().setFont(new Font("SansSerif", Font.BOLD, 12));
        JScrollPane rankingScroll = new JScrollPane(rankingTable);
        rankingScroll.setBorder(BorderFactory.createTitledBorder("Cohort Rankings (Weighted GPA)"));

        centerSplit.add(distributionPanel);
        centerSplit.add(rankingScroll);

        panel.add(kpiGrid, BorderLayout.NORTH);
        panel.add(centerSplit, BorderLayout.CENTER);
        return panel;
    }

    private JPanel buildReportCardsTab() {
        JPanel panel = new JPanel(new BorderLayout(10, 10));
        panel.setBackground(SURFACE_BG);
        panel.setBorder(new EmptyBorder(12, 12, 12, 12));

        JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 4));
        controls.setOpaque(false);

        reportSelector = new JComboBox<>();
        reportSelector.setPreferredSize(new Dimension(280, 28));
        reportSelector.addActionListener(e -> updateReportPreview());

        JButton exportBtn = new JButton("Export Cohort Report CSV...");
        exportBtn.addActionListener(e -> handleExportCsv());

        controls.add(new JLabel("Report View:"));
        controls.add(reportSelector);
        controls.add(exportBtn);

        reportPreviewArea = new JTextArea();
        reportPreviewArea.setEditable(false);
        reportPreviewArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        reportPreviewArea.setMargin(new Insets(10, 12, 10, 12));

        panel.add(controls, BorderLayout.NORTH);
        panel.add(new JScrollPane(reportPreviewArea), BorderLayout.CENTER);
        return panel;
    }

    private JPanel buildUsersTab() {
        JPanel panel = new JPanel(new BorderLayout(10, 10));
        panel.setBackground(SURFACE_BG);
        panel.setBorder(new EmptyBorder(12, 12, 12, 12));

        userTableModel = new DefaultTableModel(new String[]{"Username", "Display Name", "Role"}, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        JTable userTable = new JTable(userTableModel);
        userTable.setRowHeight(26);
        userTable.getTableHeader().setFont(new Font("SansSerif", Font.BOLD, 12));

        JPanel createPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 8));
        createPanel.setBackground(CARD_BG);
        createPanel.setBorder(BorderFactory.createTitledBorder("Create User Account (Admin Only)"));

        newUsernameField = new JTextField(11);
        newDisplayNameField = new JTextField(14);
        newPasswordField = new JPasswordField(10);
        newRoleCombo = new JComboBox<>(new User.Role[]{User.Role.TEACHER, User.Role.ADMIN});
        JButton createUserBtn = new JButton("Create User");
        createUserBtn.addActionListener(e -> handleCreateUser());

        createPanel.add(new JLabel("Username:"));
        createPanel.add(newUsernameField);
        createPanel.add(new JLabel("Name:"));
        createPanel.add(newDisplayNameField);
        createPanel.add(new JLabel("Password:"));
        createPanel.add(newPasswordField);
        createPanel.add(new JLabel("Role:"));
        createPanel.add(newRoleCombo);
        createPanel.add(createUserBtn);

        panel.add(new JScrollPane(userTable), BorderLayout.CENTER);
        panel.add(createPanel, BorderLayout.SOUTH);
        return panel;
    }

    private void refreshAllViews() {
        User current = manager.getCurrentUser();
        if (current == null) {
            return;
        }
        boolean isAdmin = current.isAdmin();

        userBadgeLabel.setText(String.format("%s [%s]", current.getDisplayName(), current.getRole()));
        addStudentBtn.setEnabled(isAdmin);
        deleteStudentBtn.setEnabled(isAdmin);
        importCsvBtn.setEnabled(isAdmin);
        saveCourseBtn.setEnabled(isAdmin);
        courseNameField.setEnabled(isAdmin);
        courseCreditsField.setEnabled(isAdmin);

        String adminTip = isAdmin ? null : "Administrator access required";
        addStudentBtn.setToolTipText(adminTip);
        deleteStudentBtn.setToolTipText(adminTip);
        importCsvBtn.setToolTipText(adminTip);
        saveCourseBtn.setToolTipText(adminTip);

        int usersIdx = tabbedPane.indexOfComponent(usersTabPanel);
        if (isAdmin && usersIdx < 0) {
            tabbedPane.addTab("Users", usersTabPanel);
        } else if (!isAdmin && usersIdx >= 0) {
            tabbedPane.removeTabAt(usersIdx);
        }

        List<Student> students = manager.getStudents();
        List<String> courses = manager.collectAllCourses();
        Map<String, Double> credits = manager.getCourseCredits();
        AnalyticsService.CohortAnalytics analytics = manager.getCohortAnalytics();

        refreshStudentTable(students, courses, credits, analytics);
        refreshCourseTable(analytics);
        refreshAnalyticsTab(analytics);
        refreshReportSelector(students);
        if (isAdmin) {
            refreshUsersTable();
        }
    }

    private void refreshStudentTable(
            List<Student> students,
            List<String> courses,
            Map<String, Double> credits,
            AnalyticsService.CohortAnalytics analytics) {

        List<String> columns = new ArrayList<>();
        columns.add("Rank");
        columns.add("ID");
        columns.add("Student Name");
        for (String course : courses) {
            double cr = Student.resolveCourseCredits(course, credits);
            columns.add(String.format("%s (%.1fcr)", course, cr));
        }
        columns.add("Credits");
        columns.add("Avg (%)");
        columns.add("Weighted GPA");
        columns.add("Grade");
        columns.add("Standing");

        studentTableModel.setDataVector(new Object[0][0], columns.toArray());
        for (Student s : students) {
            AnalyticsService.StudentStanding standing = analytics.findStandingByStudentId(s.getId());
            List<Object> row = new ArrayList<>();
            row.add(standing != null ? "#" + standing.rank : "-");
            row.add(s.getId());
            row.add(s.getName());
            for (String course : courses) {
                Double score = s.getGrade(course);
                row.add(score != null ? String.format("%.2f", score) : "-");
            }
            if (s.hasGrades()) {
                double wGpa = s.getWeightedGpa(credits);
                row.add(String.format("%.1f", s.getTotalCredits(credits)));
                row.add(String.format("%.2f", s.getAverageScore()));
                row.add(String.format("%.2f", wGpa));
                row.add(s.getLetterGrade());
                row.add(Student.gpaToAcademicStanding(wGpa));
            } else {
                row.add("0.0");
                row.add("-");
                row.add("-");
                row.add("N/A");
                row.add("No Grades");
            }
            studentTableModel.addRow(row.toArray());
        }

        DefaultTableCellRenderer rightAlign = new DefaultTableCellRenderer();
        rightAlign.setHorizontalAlignment(SwingConstants.RIGHT);
        DefaultTableCellRenderer centerAlign = new DefaultTableCellRenderer();
        centerAlign.setHorizontalAlignment(SwingConstants.CENTER);

        if (studentTable.getColumnCount() > 3) {
            studentTable.getColumnModel().getColumn(0).setCellRenderer(centerAlign);
            studentTable.getColumnModel().getColumn(0).setPreferredWidth(52);
            studentTable.getColumnModel().getColumn(1).setCellRenderer(rightAlign);
            studentTable.getColumnModel().getColumn(1).setPreferredWidth(60);
            studentTable.getColumnModel().getColumn(2).setPreferredWidth(150);
            for (int col = 3; col < studentTable.getColumnCount() - 2; col++) {
                studentTable.getColumnModel().getColumn(col).setCellRenderer(rightAlign);
            }
            studentTable.getColumnModel().getColumn(studentTable.getColumnCount() - 2)
                    .setCellRenderer(centerAlign);
        }
        applyStudentSearchFilter();

        cohortStatusBar.setText(String.format(
                "Students: %d (%d graded)  |  Class Avg: %.2f%%  |  Class Median: %.2f%%  |  Mean Weighted GPA: %.2f  |  Pass Rate: %.1f%%",
                analytics.totalStudents, analytics.gradedStudents,
                analytics.meanScore, analytics.medianScore,
                analytics.meanWeightedGpa, analytics.passRatePercent));
    }

    private void refreshCourseTable(AnalyticsService.CohortAnalytics analytics) {
        courseTableModel.setRowCount(0);
        for (AnalyticsService.CourseStats cs : analytics.courseStats) {
            if (cs.count == 0) {
                courseTableModel.addRow(new Object[]{
                        cs.course,
                        String.format("%.1f", cs.credits),
                        0, "-", "-", "-", "-", "-", "-"
                });
            } else {
                courseTableModel.addRow(new Object[]{
                        cs.course,
                        String.format("%.1f", cs.credits),
                        cs.count,
                        String.format("%.2f", cs.mean),
                        String.format("%.2f", cs.median),
                        String.format("%.2f", cs.stdDev),
                        String.format("%.2f", cs.min),
                        String.format("%.2f", cs.max),
                        String.format("%.1f%%", cs.passRatePercent)
                });
            }
        }
    }

    private void refreshAnalyticsTab(AnalyticsService.CohortAnalytics analytics) {
        kpiStudentsVal.setText(analytics.gradedStudents + " / " + analytics.totalStudents);
        kpiAvgVal.setText(String.format("%.2f%%", analytics.meanScore));
        kpiMedianVal.setText(String.format("%.2f%%", analytics.medianScore));
        kpiStdDevVal.setText(String.format("%.2f%%", analytics.stdDevScore));
        kpiGpaVal.setText(String.format("%.2f", analytics.meanWeightedGpa));
        kpiPassRateVal.setText(String.format("%.1f%%", analytics.passRatePercent));

        distributionPanel.setDistribution(analytics.gradeDistribution);

        rankingTableModel.setRowCount(0);
        for (AnalyticsService.StudentStanding st : analytics.rankings) {
            rankingTableModel.addRow(new Object[]{
                    "#" + st.rank,
                    st.student.getId(),
                    st.student.getName(),
                    String.format("%.1f", st.totalCredits),
                    String.format("%.2f", st.averageScore),
                    String.format("%.2f", st.weightedGpa),
                    st.academicStanding
            });
        }
    }

    private void refreshReportSelector(List<Student> students) {
        Object previousSelection = reportSelector.getSelectedItem();
        reportSelector.removeAllItems();
        reportSelector.addItem("Full Cohort Grade Sheet");
        for (Student s : students) {
            reportSelector.addItem(s.getId() + " - " + s.getName());
        }
        if (previousSelection != null) {
            reportSelector.setSelectedItem(previousSelection);
        }
        if (reportSelector.getSelectedIndex() < 0 && reportSelector.getItemCount() > 0) {
            reportSelector.setSelectedIndex(0);
        }
        updateReportPreview();
    }

    private void updateReportPreview() {
        Object selected = reportSelector.getSelectedItem();
        if (selected == null || manager.getCurrentUser() == null) {
            return;
        }
        String label = selected.toString();
        if (label.equals("Full Cohort Grade Sheet")) {
            reportPreviewArea.setText(manager.formatCohortReportCardText());
        } else {
            int dashIdx = label.indexOf(" - ");
            if (dashIdx > 0) {
                try {
                    int id = Integer.parseInt(label.substring(0, dashIdx).trim());
                    Student student = manager.findStudentById(id);
                    if (student != null) {
                        reportPreviewArea.setText(manager.formatStudentTranscriptText(student));
                    }
                } catch (NumberFormatException ignored) {
                    reportPreviewArea.setText(manager.formatCohortReportCardText());
                }
            }
        }
        reportPreviewArea.setCaretPosition(0);
    }

    private void refreshUsersTable() {
        userTableModel.setRowCount(0);
        for (User u : manager.getUsers()) {
            userTableModel.addRow(new Object[]{u.getUsername(), u.getDisplayName(), u.getRole()});
        }
    }

    private void applyStudentSearchFilter() {
        String query = searchField.getText();
        if (query == null || query.trim().isEmpty()) {
            studentRowSorter.setRowFilter(null);
            return;
        }
        String regex = "(?i)" + Pattern.quote(query.trim());
        studentRowSorter.setRowFilter(RowFilter.regexFilter(regex, 1, 2));
    }

    private Student getSelectedStudent() {
        int viewRow = studentTable.getSelectedRow();
        if (viewRow < 0) {
            return null;
        }
        int modelRow = studentTable.convertRowIndexToModel(viewRow);
        Object idObj = studentTableModel.getValueAt(modelRow, 1);
        if (idObj instanceof Integer) {
            return manager.findStudentById((Integer) idObj);
        }
        return null;
    }

    private void handleSwitchUser() {
        showLoginDialog(this, manager, false);
        refreshAllViews();
    }

    private void handleAddStudentDialog() {
        JTextField idField = new JTextField(12);
        JTextField nameField = new JTextField(20);

        JPanel form = new JPanel(new GridLayout(2, 2, 8, 8));
        form.add(new JLabel("Student ID (positive integer):"));
        form.add(idField);
        form.add(new JLabel("Student Full Name:"));
        form.add(nameField);

        int option = JOptionPane.showConfirmDialog(
                this, form, "Register New Student", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (option != JOptionPane.OK_OPTION) {
            return;
        }
        try {
            int id = Integer.parseInt(idField.getText().trim());
            Student student = new Student(id, nameField.getText());
            manager.addStudent(student);
            refreshAllViews();
            JOptionPane.showMessageDialog(this,
                    "Registered and saved student " + student.getId() + " - " + student.getName() + ".",
                    "Student Added", JOptionPane.INFORMATION_MESSAGE);
        } catch (NumberFormatException ex) {
            showError("Student ID must be a valid positive integer.");
        } catch (RuntimeException ex) {
            showError(ex.getMessage());
        }
    }

    private void handleDeleteSelectedStudent() {
        Student selected = getSelectedStudent();
        if (selected == null) {
            showError("Select a student row first.");
            return;
        }
        int confirm = JOptionPane.showConfirmDialog(
                this,
                "Delete student " + selected.getId() + " (" + selected.getName() + ") and all their grades?",
                "Confirm Delete",
                JOptionPane.YES_NO_OPTION,
                JOptionPane.WARNING_MESSAGE);
        if (confirm != JOptionPane.YES_OPTION) {
            return;
        }
        try {
            manager.deleteStudent(selected.getId());
            refreshAllViews();
        } catch (RuntimeException ex) {
            showError(ex.getMessage());
        }
    }

    private void handleRecordMarksDialog() {
        List<Student> students = manager.getStudents();
        if (students.isEmpty()) {
            showError("No students registered yet.");
            return;
        }

        JComboBox<String> studentCombo = new JComboBox<>();
        Student preSelected = getSelectedStudent();
        int selectedIndex = 0;
        for (int i = 0; i < students.size(); i++) {
            Student s = students.get(i);
            studentCombo.addItem(s.getId() + " - " + s.getName());
            if (preSelected != null && preSelected.getId() == s.getId()) {
                selectedIndex = i;
            }
        }
        studentCombo.setSelectedIndex(selectedIndex);

        JComboBox<String> courseCombo = new JComboBox<>(manager.collectAllCourses().toArray(new String[0]));
        courseCombo.setEditable(true);
        JTextField scoreField = new JTextField(10);

        JPanel form = new JPanel(new GridLayout(3, 2, 8, 8));
        form.add(new JLabel("Student:"));
        form.add(studentCombo);
        form.add(new JLabel("Course Name:"));
        form.add(courseCombo);
        form.add(new JLabel("Score (0 - 100):"));
        form.add(scoreField);

        int option = JOptionPane.showConfirmDialog(
                this, form, "Record / Update Marks", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (option != JOptionPane.OK_OPTION) {
            return;
        }

        try {
            String studentItem = String.valueOf(studentCombo.getSelectedItem());
            int studentId = Integer.parseInt(studentItem.substring(0, studentItem.indexOf(" - ")).trim());
            Object rawCourse = courseCombo.getEditor().getItem();
            String course = rawCourse != null ? rawCourse.toString().trim() : "";
            double score = Double.parseDouble(scoreField.getText().trim());

            manager.recordMark(studentId, course, score);
            refreshAllViews();
        } catch (NumberFormatException ex) {
            showError("Score must be a valid numeric value between 0 and 100.");
        } catch (RuntimeException ex) {
            showError(ex.getMessage());
        }
    }

    private void handleViewSelectedTranscript() {
        Student selected = getSelectedStudent();
        if (selected == null) {
            showError("Select a student row first.");
            return;
        }
        JTextArea area = new JTextArea(manager.formatStudentTranscriptText(selected));
        area.setEditable(false);
        area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        area.setMargin(new Insets(10, 12, 10, 12));
        JScrollPane scroll = new JScrollPane(area);
        scroll.setPreferredSize(new Dimension(620, 380));
        JOptionPane.showMessageDialog(
                this, scroll, "Report Card - " + selected.getName(), JOptionPane.PLAIN_MESSAGE);
    }

    private void handleImportCsv() {
        JFileChooser chooser = new JFileChooser(new File("."));
        chooser.setFileFilter(new FileNameExtensionFilter("CSV Files (*.csv)", "csv"));
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        try {
            Path path = chooser.getSelectedFile().toPath();
            CsvService.CsvImportData result = manager.importFromCsv(path);
            refreshAllViews();
            StringBuilder msg = new StringBuilder();
            msg.append(String.format("Imported %d student(s), skipped %d row(s).",
                    result.students.size(), result.skippedCount));
            if (!result.warnings.isEmpty()) {
                msg.append("\n\nWarnings:\n");
                int limit = Math.min(8, result.warnings.size());
                for (int i = 0; i < limit; i++) {
                    msg.append("- ").append(result.warnings.get(i)).append('\n');
                }
                if (result.warnings.size() > limit) {
                    msg.append("...and ").append(result.warnings.size() - limit).append(" more.");
                }
            }
            JOptionPane.showMessageDialog(this, msg.toString(), "CSV Import Result", JOptionPane.INFORMATION_MESSAGE);
        } catch (IOException | RuntimeException ex) {
            showError("CSV import failed: " + ex.getMessage());
        }
    }

    private void handleExportCsv() {
        JFileChooser chooser = new JFileChooser(new File("."));
        chooser.setSelectedFile(new File(GradeManager.DEFAULT_EXPORT_CSV));
        chooser.setFileFilter(new FileNameExtensionFilter("CSV Files (*.csv)", "csv"));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        try {
            Path outPath = chooser.getSelectedFile().toPath();
            manager.exportReportCards(outPath);
            JOptionPane.showMessageDialog(this,
                    "Exported cohort report cards to:\n" + outPath.toAbsolutePath(),
                    "Export Complete", JOptionPane.INFORMATION_MESSAGE);
        } catch (IOException | RuntimeException ex) {
            showError("CSV export failed: " + ex.getMessage());
        }
    }

    private void handleSaveCourseCredits() {
        try {
            String course = courseNameField.getText();
            double credits = Double.parseDouble(courseCreditsField.getText().trim());
            manager.setCourseCredits(course, credits);
            refreshAllViews();
            JOptionPane.showMessageDialog(this,
                    String.format("Saved course '%s' with %.1f credit(s) and recalculated weighted GPAs.",
                            course.trim(), credits),
                    "Course Credits Updated", JOptionPane.INFORMATION_MESSAGE);
        } catch (NumberFormatException ex) {
            showError("Credits must be a valid number between 0.5 and 20.0.");
        } catch (RuntimeException ex) {
            showError(ex.getMessage());
        }
    }

    private void handleCreateUser() {
        try {
            String username = newUsernameField.getText();
            String displayName = newDisplayNameField.getText();
            String password = new String(newPasswordField.getPassword());
            User.Role role = (User.Role) newRoleCombo.getSelectedItem();

            User created = manager.createUser(username, displayName, password, role);
            newUsernameField.setText("");
            newDisplayNameField.setText("");
            newPasswordField.setText("");
            refreshAllViews();
            JOptionPane.showMessageDialog(this,
                    "Created user '" + created.getUsername() + "' [" + created.getRole() + "].",
                    "User Created", JOptionPane.INFORMATION_MESSAGE);
        } catch (RuntimeException ex) {
            showError(ex.getMessage());
        }
    }

    private void showError(String message) {
        JOptionPane.showMessageDialog(this, message, "Validation / Access Error", JOptionPane.ERROR_MESSAGE);
    }

    private static JLabel createKpiValueLabel() {
        JLabel label = new JLabel("-", SwingConstants.CENTER);
        label.setFont(new Font("SansSerif", Font.BOLD, 20));
        label.setForeground(PRIMARY_BG);
        return label;
    }

    private static JPanel wrapKpiCard(String title, JLabel valueLabel) {
        JPanel card = new JPanel(new BorderLayout(4, 4));
        card.setBackground(CARD_BG);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(CARD_BORDER, 1),
                new EmptyBorder(10, 10, 10, 10)));

        JLabel titleLabel = new JLabel(title, SwingConstants.CENTER);
        titleLabel.setFont(new Font("SansSerif", Font.PLAIN, 12));
        titleLabel.setForeground(new Color(100, 116, 139));

        card.add(titleLabel, BorderLayout.NORTH);
        card.add(valueLabel, BorderLayout.CENTER);
        return card;
    }

    private static boolean showLoginDialog(Component parent, GradeManager manager, boolean exitOnCancel) {
        JDialog dialog = new JDialog(
                parent instanceof JFrame ? (JFrame) parent : null,
                "Sign In - Academic Grade Management System",
                true);
        dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        dialog.setResizable(false);

        JPanel root = new JPanel(new BorderLayout(10, 10));
        root.setBorder(new EmptyBorder(16, 18, 14, 18));
        root.setBackground(CARD_BG);

        JLabel header = new JLabel("Sign In with Teacher or Admin Credentials");
        header.setFont(new Font("SansSerif", Font.BOLD, 15));
        header.setForeground(PRIMARY_BG);

        JPanel form = new JPanel(new GridBagLayout());
        form.setOpaque(false);
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(5, 4, 5, 4);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        JTextField usernameField = new JTextField(18);
        JPasswordField passwordField = new JPasswordField(18);
        JLabel errorLabel = new JLabel(" ");
        errorLabel.setForeground(new Color(185, 28, 28));
        errorLabel.setFont(new Font("SansSerif", Font.PLAIN, 12));

        gbc.gridx = 0;
        gbc.gridy = 0;
        form.add(new JLabel("Username:"), gbc);
        gbc.gridx = 1;
        form.add(usernameField, gbc);

        gbc.gridx = 0;
        gbc.gridy = 1;
        form.add(new JLabel("Password:"), gbc);
        gbc.gridx = 1;
        form.add(passwordField, gbc);

        gbc.gridx = 0;
        gbc.gridy = 2;
        gbc.gridwidth = 2;
        JLabel hintLabel = new JLabel("Demo accounts: admin / admin123  |  teacher / teacher123");
        hintLabel.setFont(new Font("SansSerif", Font.ITALIC, 11));
        hintLabel.setForeground(new Color(100, 116, 139));
        form.add(hintLabel, gbc);

        gbc.gridy = 3;
        form.add(errorLabel, gbc);

        final boolean[] authenticated = {false};
        JButton signInBtn = new JButton("Sign In");
        JButton cancelBtn = new JButton(exitOnCancel ? "Exit" : "Cancel");

        signInBtn.addActionListener(e -> {
            String u = usernameField.getText();
            String p = new String(passwordField.getPassword());
            User user = manager.login(u, p);
            if (user != null) {
                authenticated[0] = true;
                dialog.dispose();
            } else {
                errorLabel.setText("Invalid username or password.");
                passwordField.setText("");
            }
        });

        cancelBtn.addActionListener(e -> dialog.dispose());

        JPanel btnPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        btnPanel.setOpaque(false);
        btnPanel.add(cancelBtn);
        btnPanel.add(signInBtn);

        root.add(header, BorderLayout.NORTH);
        root.add(form, BorderLayout.CENTER);
        root.add(btnPanel, BorderLayout.SOUTH);

        dialog.setContentPane(root);
        dialog.getRootPane().setDefaultButton(signInBtn);
        dialog.pack();
        dialog.setLocationRelativeTo(parent);
        dialog.setVisible(true);
        return authenticated[0];
    }

    /**
     * Custom Graphics2D panel rendering the cohort letter-grade distribution bar chart.
     */
    private static final class GradeDistributionPanel extends JPanel {
        private Map<String, Integer> distribution = new LinkedHashMap<>();

        private void setDistribution(Map<String, Integer> distribution) {
            this.distribution = new LinkedHashMap<>(distribution);
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            if (distribution.isEmpty()) {
                return;
            }
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            int width = getWidth();
            int height = getHeight();
            int leftPad = 30;
            int rightPad = 20;
            int topPad = 36;
            int bottomPad = 40;
            int chartWidth = Math.max(100, width - leftPad - rightPad);
            int chartHeight = Math.max(80, height - topPad - bottomPad);

            int maxCount = 1;
            for (int count : distribution.values()) {
                maxCount = Math.max(maxCount, count);
            }

            int bands = distribution.size();
            int slotWidth = chartWidth / bands;
            int barWidth = Math.max(14, (int) (slotWidth * 0.62));

            g2.setColor(new Color(203, 213, 225));
            g2.drawLine(leftPad, topPad + chartHeight, leftPad + chartWidth, topPad + chartHeight);

            int i = 0;
            for (Map.Entry<String, Integer> entry : distribution.entrySet()) {
                String letter = entry.getKey();
                int count = entry.getValue();

                int barHeight = (int) Math.round((count / (double) maxCount) * (chartHeight - 16));
                int x = leftPad + i * slotWidth + (slotWidth - barWidth) / 2;
                int y = topPad + chartHeight - barHeight;

                g2.setColor(colorForLetter(letter));
                g2.fillRoundRect(x, y, barWidth, barHeight, 6, 6);

                g2.setColor(new Color(30, 41, 59));
                g2.setFont(new Font("SansSerif", Font.BOLD, 11));
                String countStr = String.valueOf(count);
                int countW = g2.getFontMetrics().stringWidth(countStr);
                g2.drawString(countStr, x + (barWidth - countW) / 2, Math.max(topPad + 12, y - 5));

                int letterW = g2.getFontMetrics().stringWidth(letter);
                g2.drawString(letter, x + (barWidth - letterW) / 2, topPad + chartHeight + 18);
                i++;
            }
            g2.dispose();
        }

        private static Color colorForLetter(String letter) {
            if (letter.startsWith("A")) {
                return new Color(22, 163, 74);
            }
            if (letter.startsWith("B")) {
                return new Color(37, 99, 235);
            }
            if (letter.startsWith("C")) {
                return new Color(217, 119, 6);
            }
            if (letter.startsWith("D")) {
                return new Color(234, 88, 12);
            }
            return new Color(220, 38, 38);
        }
    }
}
