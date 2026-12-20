package client;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JPanel;
import javax.swing.KeyStroke;

// 랭킹, 게임 방법, 설정 창이 같이 쓰는 창 틀 (제목, 내용, [닫기])
public class PixelDialog extends JDialog {
    protected final JPanel body = Theme.card();

    public PixelDialog(Window owner, String title, Color titleColor, int width, int height) {
        super(owner, title, ModalityType.APPLICATION_MODAL);
        JPanel root = new Theme.BackgroundPanel(new BorderLayout(0, 14));
        root.setBorder(BorderFactory.createEmptyBorder(16, 20, 16, 20));
        setContentPane(root);

        root.add(Theme.label(title, Theme.TITLE, titleColor), BorderLayout.NORTH);
        body.setLayout(new BorderLayout(0, 10));
        body.setBorder(BorderFactory.createEmptyBorder(14, 16, 16, 16));
        root.add(body, BorderLayout.CENTER);

        Theme.RoundButton close = Theme.button("닫기", Theme.NEUTRAL);
        close.setPreferredSize(new Dimension(96, 40));
        close.addActionListener(e -> dispose());
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        buttons.setOpaque(false);
        buttons.add(close);
        root.add(buttons, BorderLayout.SOUTH);

        root.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "close");
        root.getActionMap().put("close", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                close.doClick();
            }
        });

        setSize(width, height);
        setResizable(false);
        setLocationRelativeTo(owner);
    }
}
