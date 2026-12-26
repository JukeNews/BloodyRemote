import SwiftUI
import UIKit

struct ScreenMirrorView: View {
    @ObservedObject var api: PcApi
    @Binding var isFullscreen: Bool
    @State private var frame: UIImage?
    @State private var streaming = false
    @State private var scale: CGFloat = 1.0
    @State private var lastScale: CGFloat = 1.0
    @State private var offset: CGSize = .zero
    @State private var lastOffset: CGSize = .zero
    @State private var hudExpanded = true
    @State private var autoKb = true
    @State private var rightClickMode = false
    @State private var showKbBar = false
    @State private var kbText = ""

    var body: some View {
        ZStack {
            Color.black.ignoresSafeArea()
            GeometryReader { geo in
                ZStack {
                    if let img = frame {
                        Image(uiImage: img)
                            .resizable()
                            .aspectRatio(contentMode: .fit)
                            .scaleEffect(scale)
                            .offset(offset)
                            .frame(width: geo.size.width, height: geo.size.height)
                            .contentShape(Rectangle())
                            .gesture(
                                MagnificationGesture()
                                    .onChanged { val in scale = min(5.0, max(1.0, lastScale * val)) }
                                    .onEnded { _ in lastScale = scale; if scale <= 1.01 { resetZoom() } }
                            )
                            .simultaneousGesture(
                                DragGesture(minimumDistance: 4)
                                    .onChanged { g in
                                        guard scale > 1.01 else { return }
                                        offset = CGSize(width: lastOffset.width + g.translation.width, height: lastOffset.height + g.translation.height)
                                    }
                                    .onEnded { _ in lastOffset = offset }
                            )
                            .simultaneousGesture(
                                SpatialTapGesture(count: 2).onEnded { ev in
                                    tapAt(ev.location, in: geo.size, img: img, button: 0, doubleClick: true)
                                }
                            )
                            .simultaneousGesture(
                                SpatialTapGesture(count: 1).onEnded { ev in
                                    tapAt(ev.location, in: geo.size, img: img, button: rightClickMode ? 1 : 0, doubleClick: false)
                                }
                            )
                            .simultaneousGesture(
                                LongPressGesture(minimumDuration: 0.45).onEnded { _ in
                                    UIImpactFeedbackGenerator(style: .medium).impactOccurred()
                                    Task { await api.post("/api/input/mouse/button", ["button": "right", "action": "click"]) }
                                }
                            )
                    } else {
                        (streaming ? Text("Capturing desktop...") : Text("Tap Start Live Mirror"))
                            .foregroundColor(.gray)
                    }
                }
            }

            if isFullscreen {
                VStack {
                    HStack {
                        Spacer()
                        HStack(spacing: 6) {
                            if hudExpanded {
                                hudBtn("⌨", active: showKbBar) { showKbBar.toggle() }
                                hudBtn("Auto-KB", active: autoKb) { autoKb.toggle() }
                                hudBtn("R-Click", active: rightClickMode) { rightClickMode.toggle() }
                                hudBtn("1:1", active: false) { resetZoom() }
                                hudBtn("✕", active: false) { isFullscreen = false; showKbBar = false }
                            }
                            hudBtn(hudExpanded ? "▸" : "HUD", active: true) { hudExpanded.toggle() }
                        }
                        .padding(6)
                        .background(Color(red: 0.04, green: 0.05, blue: 0.07).opacity(0.88))
                        .overlay(Capsule().stroke(Color(red: 0.88, green: 0.11, blue: 0.28), lineWidth: 1))
                        .clipShape(Capsule())
                        .padding(.trailing, 10)
                        .padding(.top, 8)
                    }
                    Spacer()
                    if showKbBar {
                        VStack(spacing: 8) {
                            HStack(spacing: 8) {
                                TextField("Type to PC...", text: $kbText)
                                    .textFieldStyle(.roundedBorder)
                                    .onSubmit { sendKb() }
                                Button("Send") { sendKb() }
                                    .buttonStyle(.borderedProminent)
                                    .tint(Color(red: 0.88, green: 0.11, blue: 0.28))
                            }
                            HStack(spacing: 6) {
                                ForEach([("⌫","key:backspace"),("↵","key:enter"),("Esc","key:esc"),("Tab","key:tab"),("Ctrl+V","combo:ctrl+v")], id: \.0) { label, act in
                                    Button(label) { api.runAction(act) }
                                        .font(.caption.bold())
                                        .frame(maxWidth: .infinity)
                                        .padding(.vertical, 6)
                                        .background(Color.white.opacity(0.12))
                                        .foregroundColor(.white)
                                        .cornerRadius(8)
                                }
                            }
                        }
                        .padding(10)
                        .background(Color(red: 0.07, green: 0.09, blue: 0.12).opacity(0.95))
                        .cornerRadius(14)
                        .padding(10)
                    }
                }
            }
        }
        .statusBarHidden(isFullscreen)
        .task(id: streaming) {
            while streaming && !Task.isCancelled {
                let hiRes = isFullscreen || scale > 1.15
                if let img = await api.fetchScreenFrame(width: hiRes ? 1280 : 960, quality: hiRes ? 72 : 65) {
                    frame = img
                }
                try? await Task.sleep(nanoseconds: isFullscreen ? 140_000_000 : 180_000_000)
            }
        }
        .onAppear { if isFullscreen { streaming = true } }
        .onDisappear { streaming = false }
    }

    private func hudBtn(_ title: String, active: Bool, action: @escaping () -> Void) -> some View {
        Button(LocalizedStringKey(title), action: action)
            .font(.caption2.bold())
            .padding(.horizontal, 9)
            .padding(.vertical, 6)
            .background(active ? Color(red: 0.88, green: 0.11, blue: 0.28) : Color.white.opacity(0.14))
            .foregroundColor(.white)
            .clipShape(Capsule())
    }

    private func sendKb() {
        api.sendText(kbText)
        kbText = ""
    }

    private func resetZoom() {
        scale = 1.0; lastScale = 1.0; offset = .zero; lastOffset = .zero
    }

    private func tapAt(_ pt: CGPoint, in size: CGSize, img: UIImage, button: Int, doubleClick: Bool) {
        let fit = min(size.width / img.size.width, size.height / img.size.height)
        let dispW = img.size.width * fit
        let dispH = img.size.height * fit
        let cx = size.width * 0.5, cy = size.height * 0.5
        // Invert scale + offset around center
        let ux = (pt.x - cx - offset.width) / scale + cx
        let uy = (pt.y - cy - offset.height) / scale + cy
        let ox = (size.width - dispW) * 0.5
        let oy = (size.height - dispH) * 0.5
        let nx = (ux - ox) / dispW
        let ny = (uy - oy) / dispH
        guard nx >= 0, nx <= 1, ny >= 0, ny <= 1 else { return }
        let px = Int(round(nx * CGFloat(api.screenW)))
        let py = Int(round(ny * CGFloat(api.screenH)))
        UIImpactFeedbackGenerator(style: .light).impactOccurred()
        Task {
            await api.post("/api/input/mouse/abs", ["x": px, "y": py, "button": button])
            if doubleClick {
                try? await Task.sleep(nanoseconds: 55_000_000)
                await api.post("/api/input/mouse/button", ["button": "left", "action": "click"])
            }
            if isFullscreen && autoKb && button == 0 && !doubleClick {
                try? await Task.sleep(nanoseconds: 130_000_000)
                if await api.isTextCursor() { showKbBar = true }
            }
        }
    }
}
