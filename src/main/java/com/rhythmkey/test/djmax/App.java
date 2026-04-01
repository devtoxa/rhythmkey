package com.rhythmkey.test.djmax;

import com.github.kwhat.jnativehook.GlobalScreen;
import com.github.kwhat.jnativehook.NativeHookException;
import com.github.kwhat.jnativehook.keyboard.NativeKeyEvent;
import com.github.kwhat.jnativehook.keyboard.NativeKeyListener;

import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Level;
import java.util.logging.Logger;

public class App extends JFrame implements NativeKeyListener {

    private final ConcurrentHashMap<String, KeyPanel> keyMap = new ConcurrentHashMap<>();
    private KeyPanel targetPanel = null;
    private boolean isSettingMode = false;
    private PlayFieldWindow playField;

    public App() {
        setTitle("DJMAX Visualizer - Keyboard Speed Control");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setAlwaysOnTop(true);
        getContentPane().setBackground(Color.BLACK);
        setLayout(new BoxLayout(getContentPane(), BoxLayout.Y_AXIS));

        Logger.getLogger(GlobalScreen.class.getPackage().getName()).setLevel(Level.OFF);

        // --- 0. 설정 컨트롤바 ---
        JButton setBtn = new JButton("키 설정 모드: OFF");
        setBtn.setFocusable(false);
        setBtn.addActionListener(e -> {
            isSettingMode = !isSettingMode;
            setBtn.setText(isSettingMode ? "설정 중: 패널 클릭 후 키 누르기" : "키 설정 모드: OFF");
            if (!isSettingMode) targetPanel = null;
            repaint();
        });
        add(setBtn);

        // --- 1. 메인 건반 ---
        JPanel mainRow = new JPanel(new FlowLayout(FlowLayout.CENTER, 5, 10));
        mainRow.setBackground(Color.BLACK);
        KeyPanel ak = new KeyPanel("A", Color.WHITE, 55, 120, 0);
        KeyPanel sk = new KeyPanel("S", new Color(100, 200, 255), 55, 120, 1);
        KeyPanel dk = new KeyPanel("D", Color.WHITE, 55, 120, 2);
        KeyPanel lk = new KeyPanel("L", Color.WHITE, 55, 120, 3);
        KeyPanel colk = new KeyPanel(";", new Color(100, 200, 255), 55, 120, 4);
        KeyPanel quotk = new KeyPanel("'", Color.WHITE, 55, 120, 5);
        
        mainRow.add(ak); mainRow.add(sk); mainRow.add(dk);
        mainRow.add(Box.createRigidArea(new Dimension(20, 0)));
        mainRow.add(lk); mainRow.add(colk); mainRow.add(quotk);

        // --- 2. 트리거 & 사이드 ---
        JPanel subRow = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 5));
        subRow.setBackground(Color.BLACK);
        KeyPanel lt = new KeyPanel("L-TRIG", new Color(0, 255, 150, 150), 180, 45, 6); 
        KeyPanel rt = new KeyPanel("R-TRIG", new Color(0, 255, 150, 150), 180, 45, 7);
        subRow.add(lt); subRow.add(rt);

        JPanel sideRow = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 5));
        sideRow.setBackground(Color.BLACK);
        KeyPanel ls = new KeyPanel("L-SIDE", new Color(255, 100, 0), 180, 30, 8);
        KeyPanel rs = new KeyPanel("R-SIDE", new Color(255, 100, 0), 180, 30, 9);
        sideRow.add(ls); sideRow.add(rs);

        add(mainRow); add(subRow); add(sideRow);

        // 초기 매핑
        bindInitialKey(42, 2, ls); bindInitialKey(3638, 3, rs);
        bindInitialKey(30, 1, ak); bindInitialKey(31, 1, sk); bindInitialKey(32, 1, dk);
        bindInitialKey(38, 1, lk); bindInitialKey(39, 1, colk); bindInitialKey(40, 1, quotk);
        bindInitialKey(57, 1, lt); bindInitialKey(112, 1, rt);

        playField = new PlayFieldWindow();

        try {
            GlobalScreen.registerNativeHook();
            GlobalScreen.addNativeKeyListener(this);
        } catch (NativeHookException ex) { ex.printStackTrace(); }

        pack();
        setLocation(50, 100);
        setVisible(true);
    }

    private void bindInitialKey(int code, int loc, KeyPanel panel) {
        String id = code + "_" + loc;
        keyMap.put(id, panel);
        panel.setBoundId(id);
        panel.setLabel(NativeKeyEvent.getKeyText(code)); 
    }

    @Override
    public void nativeKeyPressed(NativeKeyEvent e) {
        // 배속 조절 키 감지 (1번: 감소, 2번: 증가)
        if (e.getKeyCode() == NativeKeyEvent.VC_1) {
            playField.adjustSpeed(-0.1f);
            return;
        }
        if (e.getKeyCode() == NativeKeyEvent.VC_2) {
            playField.adjustSpeed(0.1f);
            return;
        }

        String id = e.getKeyCode() + "_" + e.getKeyLocation();
        if (isSettingMode && targetPanel != null) {
            String newId = e.getKeyCode() + "_" + e.getKeyLocation();
            keyMap.entrySet().removeIf(entry -> entry.getValue() == targetPanel);
            keyMap.put(newId, targetPanel);
            targetPanel.setLabel(NativeKeyEvent.getKeyText(e.getKeyCode()));
            targetPanel.setBoundId(newId);
            targetPanel = null; repaint(); return;
        }

        KeyPanel p = keyMap.get(id);
        if (p != null && !p.isPressed) {
            p.setPressed(true);
            playField.startLongNote(p.laneIndex);
        }
    }

    @Override
    public void nativeKeyReleased(NativeKeyEvent e) {
        KeyPanel p = keyMap.get(e.getKeyCode() + "_" + e.getKeyLocation());
        if (p != null) {
            p.setPressed(false);
            playField.endLongNote(p.laneIndex);
        }
    }

    @Override public void nativeKeyTyped(NativeKeyEvent e) {}

    class KeyPanel extends JPanel {
        String label; Color hitColor; boolean isPressed = false;
        String boundId = ""; int laneIndex;

        public KeyPanel(String label, Color color, int w, int h, int lane) {
            this.label = label; this.hitColor = color; this.laneIndex = lane;
            setPreferredSize(new Dimension(w, h));
            setBackground(new Color(45, 45, 45));
            setBorder(BorderFactory.createLineBorder(Color.DARK_GRAY));
            addMouseListener(new MouseAdapter() {
                public void mouseClicked(MouseEvent e) { if(isSettingMode) { targetPanel = KeyPanel.this; repaint(); } }
            });
        }
        public void setLabel(String l) { this.label = l.toUpperCase(); }
        public void setBoundId(String id) { this.boundId = id; }
        public void setPressed(boolean p) { this.isPressed = p; setBackground(p ? hitColor : new Color(45, 45, 45)); }
        @Override protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            if (targetPanel == this) { g.setColor(Color.YELLOW); g.drawRect(0,0,getWidth()-1,getHeight()-1); }
            g.setColor(isPressed ? Color.BLACK : Color.LIGHT_GRAY);
            g.setFont(new Font("SansSerif", Font.BOLD, 12));
            FontMetrics fm = g.getFontMetrics();
            g.drawString(label, (getWidth()-fm.stringWidth(label))/2, getHeight()/2 + 5);
            g.setFont(new Font("Monospaced", Font.PLAIN, 9));
            g.drawString(boundId, 5, getHeight() - 5);
        }
    }

    class PlayFieldWindow extends JFrame {
        private final List<Note> notes = new CopyOnWriteArrayList<>();
        private final Note[] currentLongNotes = new Note[10];
        private final int LANE_WIDTH = 34;
        private final int START_X = 50;
        
        private float speedMultiplier = 1.0f; 
        private JLabel speedLabel;

        public PlayFieldWindow() {
            setTitle("Play Field");
            setSize(320, 800);
            setLocation(600, 100);
            setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
            setLayout(new BorderLayout());

            // 상단 배속 표시 레이블 (버튼 대신 레이블로 변경)
            speedLabel = new JLabel("SPEED: 1.0x (Key 1:-, 2:+)", SwingConstants.CENTER);
            speedLabel.setOpaque(true);
            speedLabel.setBackground(Color.DARK_GRAY);
            speedLabel.setForeground(Color.WHITE);
            speedLabel.setPreferredSize(new Dimension(320, 30));
            add(speedLabel, BorderLayout.NORTH);

            JPanel p = new JPanel() {
                @Override protected void paintComponent(Graphics g) {
                    super.paintComponent(g);
                    setBackground(Color.BLACK);
                    Graphics2D g2 = (Graphics2D) g;
                    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

                    g2.setColor(new Color(60, 60, 60));
                    for(int i=0; i<=6; i++) {
                        int x = START_X + i * LANE_WIDTH;
                        g2.drawLine(x, 0, x, 800);
                    }

                    g2.setColor(new Color(255, 255, 255, 50));
                    g2.drawLine(START_X, 700, START_X + 6 * LANE_WIDTH, 700);

                    for(Note n : notes) {
                        if(n.lane < 6) { 
                            g2.setColor(n.lane % 3 == 1 ? new Color(100, 200, 255) : Color.WHITE);
                            g2.fillRect(START_X + n.lane * LANE_WIDTH + 2, (int)n.y, LANE_WIDTH - 4, (int)n.height);
                        } else if(n.lane == 6) { 
                            g2.setColor(new Color(0, 255, 150, 160));
                            g2.fillRect(START_X + 2, (int)n.y, (LANE_WIDTH * 3) - 4, (int)n.height);
                        } else if(n.lane == 7) { 
                            g2.setColor(new Color(0, 255, 150, 160));
                            g2.fillRect(START_X + (LANE_WIDTH * 3) + 2, (int)n.y, (LANE_WIDTH * 3) - 4, (int)n.height);
                        } else { 
                            g2.setColor(new Color(255, 150, 0, 200));
                            int sideX = (n.lane == 8) ? START_X : START_X + (LANE_WIDTH * 3);
                            g2.fillRect(sideX + 2, (int)n.y, (LANE_WIDTH * 3) - 4, (int)n.height);
                        }
                    }
                }
            };
            add(p, BorderLayout.CENTER); 
            setVisible(true);

            new Thread(() -> {
                while(true) {
                    float currentSpeed = 8.0f * speedMultiplier; 
                    for(Note n : notes) {
                        if(!n.isActive) n.y += currentSpeed;
                        else n.height += currentSpeed;
                        if(n.y > 800) notes.remove(n);
                    }
                    p.repaint();
                    try { Thread.sleep(15); } catch(Exception ignored){}
                }
            }).start();
        }

        // 배속 조절 메서드
        public void adjustSpeed(float delta) {
            speedMultiplier += delta;
            if (speedMultiplier < 0.1f) speedMultiplier = 0.1f; // 최소 배속
            if (speedMultiplier > 10.0f) speedMultiplier = 10.0f; // 최대 배속
            speedLabel.setText(String.format("SPEED: %.1fx (Key 1:-, 2:+)", speedMultiplier));
        }

        public void startLongNote(int lane) {
            if(lane < 0) return;
            Note newNote = new Note(lane, 0);
            notes.add(newNote);
            currentLongNotes[lane] = newNote;
        }

        public void endLongNote(int lane) {
            if(lane < 0 || currentLongNotes[lane] == null) return;
            currentLongNotes[lane].isActive = false;
            currentLongNotes[lane] = null;
        }

        class Note {
            int lane;
            float y, height = 15.0f;
            boolean isActive = true;
            Note(int l, float y) { this.lane = l; this.y = y; }
        }
    }

    public static void main(String[] args) { SwingUtilities.invokeLater(App::new); }
}