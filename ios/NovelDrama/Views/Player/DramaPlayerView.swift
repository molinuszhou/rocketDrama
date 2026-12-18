import AVFoundation
import AVKit
import Combine
import SwiftUI

public struct DramaPlayerView: View {
    @EnvironmentObject private var viewModel: AppViewModel
    @Environment(\.dismiss) private var dismiss

    public let session: PlayerSession

    @State private var currentEpisodeIndex: Int
    @State private var currentSeconds: Double
    @State private var durationSeconds: Double
    @State private var isPlaying: Bool = true
    @State private var isControlsVisible: Bool = true
    @State private var playbackSpeed: Float = 1.0
    @State private var player: AVPlayer? = nil

    @State private var isEpisodePickerPresented: Bool = false
    @State private var isSpeedPickerPresented: Bool = false
    @State private var isQualityPickerPresented: Bool = false
    @State private var isSynopsisPresented: Bool = false

    private let ticker = Timer.publish(every: 0.5, on: .main, in: .common).autoconnect()
    private let speedOptions: [Float] = [0.75, 1.0, 1.25, 1.5, 2.0]

    public init(session: PlayerSession) {
        self.session = session
        _currentEpisodeIndex = State(initialValue: session.startEpisodeIndex)
        _currentSeconds = State(initialValue: Double(session.resumeSeconds))
        let initialDuration = session.drama.episodes.indices.contains(session.startEpisodeIndex)
            ? Double(max(30, session.drama.episodes[session.startEpisodeIndex].durationSeconds))
            : 90.0
        _durationSeconds = State(initialValue: initialDuration)
    }

    private var activeEpisode: DramaEpisode? {
        guard session.drama.episodes.indices.contains(currentEpisodeIndex) else { return nil }
        return session.drama.episodes[currentEpisodeIndex]
    }

    public var body: some View {
        ZStack {
            Color.black.ignoresSafeArea()

            videoStage
                .contentShape(Rectangle())
                .onTapGesture {
                    isPlaying.toggle()
                    syncAVPlayerPlayState()
                    withAnimation(.easeInOut(duration: 0.2)) {
                        isControlsVisible = true
                    }
                }
                .gesture(
                    DragGesture(minimumDistance: 44)
                        .onEnded { value in
                            if value.translation.height < -60 {
                                switchEpisode(by: 1)
                            } else if value.translation.height > 60 {
                                switchEpisode(by: -1)
                            }
                        }
                )

            if isControlsVisible || !isPlaying {
                chromeOverlay
            }
        }
        .onAppear {
            loadEpisode(index: currentEpisodeIndex, seekSeconds: session.resumeSeconds)
        }
        .onDisappear {
            persistCurrentCheckpoint()
            player?.pause()
            player = nil
        }
        .onReceive(ticker) { _ in
            guard isPlaying else { return }
            if let player, let currentItem = player.currentItem, currentItem.status == .readyToPlay {
                let pos = CMTimeGetSeconds(player.currentTime())
                let dur = CMTimeGetSeconds(currentItem.duration)
                if pos.isFinite { currentSeconds = max(0, pos) }
                if dur.isFinite, dur > 0 { durationSeconds = dur }
                if currentSeconds >= durationSeconds - 0.3 {
                    advanceOrPause()
                }
            } else {
                currentSeconds += Double(playbackSpeed) * 0.5
                if currentSeconds >= durationSeconds {
                    advanceOrPause()
                }
            }
            if Int(currentSeconds * 2) % 6 == 0 {
                persistCurrentCheckpoint()
            }
        }
        .sheet(isPresented: $isEpisodePickerPresented) {
            episodePickerSheet
        }
        .sheet(isPresented: $isSpeedPickerPresented) {
            speedPickerSheet
        }
        .sheet(isPresented: $isQualityPickerPresented) {
            qualityPickerSheet
        }
        .sheet(isPresented: $isSynopsisPresented) {
            synopsisSheet
        }
        .statusBar(hidden: !isControlsVisible)
        .preferredColorScheme(.dark)
    }

    private var videoStage: some View {
        ZStack {
            if let player {
                AVPlayerLayerView(player: player)
                    .ignoresSafeArea()
            } else {
                DramaPosterArtwork(drama: session.drama, cornerRadius: 0)
                    .blur(radius: 18)
                    .opacity(0.45)
                    .ignoresSafeArea()

                VStack(spacing: 14) {
                    DramaPosterArtwork(drama: session.drama, cornerRadius: 18)
                        .frame(width: 176, height: 236)
                        .shadow(color: .black.opacity(0.6), radius: 20, y: 10)

                    Text(viewModel.t("episode_progress", currentEpisodeIndex + 1, session.drama.totalEpisodes))
                        .font(.system(size: 14, weight: .bold))
                        .foregroundColor(NovelDramaTheme.accent)
                        .padding(.horizontal, 12)
                        .padding(.vertical, 5)
                        .background(Capsule().fill(Color.black.opacity(0.55)))
                }
            }

            if !isPlaying {
                Circle()
                    .fill(Color.black.opacity(0.55))
                    .frame(width: 68, height: 68)
                    .overlay(
                        Image(systemName: "play.fill")
                            .font(.system(size: 26, weight: .bold))
                            .foregroundColor(NovelDramaTheme.accent)
                            .offset(x: 2)
                    )
            }
        }
    }

    private var chromeOverlay: some View {
        VStack(spacing: 0) {
            HStack(spacing: 12) {
                Button {
                    persistCurrentCheckpoint()
                    dismiss()
                } label: {
                    Image(systemName: "chevron.left")
                        .font(.system(size: 18, weight: .bold))
                        .foregroundColor(.white)
                        .frame(width: 40, height: 40)
                        .background(Circle().fill(Color.black.opacity(0.55)))
                }

                VStack(alignment: .leading, spacing: 2) {
                    Text(session.drama.title)
                        .font(.system(size: 16, weight: .bold))
                        .foregroundColor(.white)
                        .lineLimit(1)
                    Text(viewModel.t("episode_progress", currentEpisodeIndex + 1, session.drama.totalEpisodes))
                        .font(.system(size: 12))
                        .foregroundColor(NovelDramaTheme.gold)
                }

                Spacer()

                Button {
                    isSynopsisPresented = true
                } label: {
                    Image(systemName: "info.circle")
                        .font(.system(size: 18, weight: .semibold))
                        .foregroundColor(.white)
                        .frame(width: 40, height: 40)
                        .background(Circle().fill(Color.black.opacity(0.55)))
                }
            }
            .padding(.horizontal, 16)
            .padding(.top, 12)
            .padding(.bottom, 16)
            .background(
                LinearGradient(
                    colors: [Color.black.opacity(0.75), Color.clear],
                    startPoint: .top,
                    endPoint: .bottom
                )
            )

            Spacer()

            VStack(spacing: 12) {
                HStack(spacing: 10) {
                    Text(formatClock(currentSeconds))
                        .font(.system(size: 11.5, design: .monospaced))
                        .foregroundColor(NovelDramaTheme.textMuted)
                    Slider(
                        value: Binding(
                            get: { min(currentSeconds, max(1, durationSeconds)) },
                            set: { newVal in
                                currentSeconds = newVal
                                player?.seek(to: CMTime(seconds: newVal, preferredTimescale: 600))
                            }
                        ),
                        in: 0...max(1, durationSeconds)
                    )
                    .tint(NovelDramaTheme.accent)
                    Text(formatClock(durationSeconds))
                        .font(.system(size: 11.5, design: .monospaced))
                        .foregroundColor(NovelDramaTheme.textMuted)
                }

                let isFav = viewModel.isFavorite(session.drama.id)
                HStack(spacing: 8) {
                    dockButton(icon: isPlaying ? "pause.fill" : "play.fill", label: nil) {
                        isPlaying.toggle()
                        syncAVPlayerPlayState()
                    }
                    dockButton(icon: "list.number", label: viewModel.t("episodes")) {
                        isEpisodePickerPresented = true
                    }
                    dockButton(icon: "speedometer", label: String(format: "%.2gx", playbackSpeed)) {
                        isSpeedPickerPresented = true
                    }
                    dockButton(
                        icon: "sparkles.tv",
                        label: viewModel.resolutionPreference == .hd ? "HD" : viewModel.t("quality")
                    ) {
                        isQualityPickerPresented = true
                    }
                    dockButton(
                        icon: isFav ? "heart.fill" : "heart",
                        label: nil,
                        tint: isFav ? NovelDramaTheme.coral : .white
                    ) {
                        viewModel.toggleFavorite(session.drama)
                    }
                }
            }
            .padding(.horizontal, 16)
            .padding(.top, 20)
            .padding(.bottom, 18)
            .background(
                LinearGradient(
                    colors: [Color.clear, Color.black.opacity(0.88)],
                    startPoint: .top,
                    endPoint: .bottom
                )
            )
        }
    }

    private func dockButton(
        icon: String,
        label: String?,
        tint: Color = .white,
        action: @escaping () -> Void
    ) -> some View {
        Button(action: action) {
            HStack(spacing: 5) {
                Image(systemName: icon)
                    .font(.system(size: 13.5, weight: .semibold))
                if let label {
                    Text(label)
                        .font(.system(size: 12, weight: .semibold))
                        .lineLimit(1)
                }
            }
            .foregroundColor(tint)
            .frame(maxWidth: .infinity)
            .frame(height: 40)
            .background(
                RoundedRectangle(cornerRadius: 14, style: .continuous)
                    .fill(NovelDramaTheme.surface.opacity(0.88))
            )
        }
        .buttonStyle(.plain)
    }

    private var episodePickerSheet: some View {
        let columns = Array(repeating: GridItem(.flexible(), spacing: 10), count: 5)
        return NavigationStack {
            ScrollView {
                LazyVGrid(columns: columns, spacing: 10) {
                    ForEach(0..<session.drama.totalEpisodes, id: \.self) { idx in
                        let active = idx == currentEpisodeIndex
                        Button {
                            isEpisodePickerPresented = false
                            loadEpisode(index: idx, seekSeconds: 0)
                        } label: {
                            Text("\(idx + 1)")
                                .font(.system(size: 14, weight: .bold))
                                .foregroundColor(active ? NovelDramaTheme.ink : NovelDramaTheme.textPrimary)
                                .frame(maxWidth: .infinity)
                                .frame(height: 44)
                                .background(
                                    RoundedRectangle(cornerRadius: 12, style: .continuous)
                                        .fill(active ? NovelDramaTheme.accent : NovelDramaTheme.surface)
                                )
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(20)
            }
            .background(NovelDramaTheme.background.ignoresSafeArea())
            .navigationTitle(viewModel.t("episodes"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button(viewModel.t("close")) { isEpisodePickerPresented = false }
                        .foregroundColor(NovelDramaTheme.accent)
                }
            }
        }
        .preferredColorScheme(.dark)
    }

    private var speedPickerSheet: some View {
        NavigationStack {
            VStack(spacing: 10) {
                ForEach(speedOptions, id: \.self) { speed in
                    let active = abs(speed - playbackSpeed) < 0.01
                    Button {
                        playbackSpeed = speed
                        syncAVPlayerPlayState()
                        isSpeedPickerPresented = false
                    } label: {
                        HStack {
                            Text(String(format: "%.2gx", speed))
                                .font(.system(size: 15, weight: active ? .bold : .medium))
                                .foregroundColor(active ? NovelDramaTheme.ink : NovelDramaTheme.textPrimary)
                            Spacer()
                            if active {
                                Image(systemName: "checkmark")
                                    .foregroundColor(NovelDramaTheme.ink)
                            }
                        }
                        .padding(.horizontal, 16)
                        .frame(height: 48)
                        .background(
                            RoundedRectangle(cornerRadius: 14, style: .continuous)
                                .fill(active ? NovelDramaTheme.accent : NovelDramaTheme.surface)
                        )
                    }
                    .buttonStyle(.plain)
                }
                Spacer()
            }
            .padding(20)
            .background(NovelDramaTheme.background.ignoresSafeArea())
            .navigationTitle(viewModel.t("speed"))
            .navigationBarTitleDisplayMode(.inline)
        }
        .preferredColorScheme(.dark)
    }

    private var qualityPickerSheet: some View {
        NavigationStack {
            VStack(spacing: 10) {
                ForEach(VideoResolutionPreference.allCases, id: \.self) { pref in
                    let active = viewModel.resolutionPreference == pref
                    let title = viewModel.t(pref == .hd ? "quality_hd" : "quality_data_saver")
                    Button {
                        viewModel.setResolutionPreference(pref)
                        isQualityPickerPresented = false
                    } label: {
                        HStack {
                            Text(title)
                                .font(.system(size: 15, weight: active ? .bold : .medium))
                                .foregroundColor(active ? NovelDramaTheme.ink : NovelDramaTheme.textPrimary)
                            Spacer()
                            if active {
                                Image(systemName: "checkmark")
                                    .foregroundColor(NovelDramaTheme.ink)
                            }
                        }
                        .padding(.horizontal, 16)
                        .frame(height: 48)
                        .background(
                            RoundedRectangle(cornerRadius: 14, style: .continuous)
                                .fill(active ? NovelDramaTheme.accent : NovelDramaTheme.surface)
                        )
                    }
                    .buttonStyle(.plain)
                }
                Spacer()
            }
            .padding(20)
            .background(NovelDramaTheme.background.ignoresSafeArea())
            .navigationTitle(viewModel.t("quality"))
            .navigationBarTitleDisplayMode(.inline)
        }
        .preferredColorScheme(.dark)
    }

    private var synopsisSheet: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    Text(session.drama.title)
                        .font(.system(size: 20, weight: .bold))
                        .foregroundColor(NovelDramaTheme.textPrimary)
                    if !session.drama.genres.isEmpty {
                        Text(session.drama.genres.joined(separator: " · "))
                            .font(.system(size: 13))
                            .foregroundColor(NovelDramaTheme.accent)
                    }
                    Text(session.drama.synopsis.isEmpty ? viewModel.t("no_description") : session.drama.synopsis)
                        .font(.system(size: 14))
                        .lineSpacing(4)
                        .foregroundColor(NovelDramaTheme.textMuted)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(20)
            }
            .background(NovelDramaTheme.background.ignoresSafeArea())
            .navigationTitle(viewModel.t("description"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button(viewModel.t("close")) { isSynopsisPresented = false }
                        .foregroundColor(NovelDramaTheme.accent)
                }
            }
        }
        .preferredColorScheme(.dark)
    }

    private func loadEpisode(index: Int, seekSeconds: Int) {
        let clamped = max(0, min(index, session.drama.totalEpisodes - 1))
        currentEpisodeIndex = clamped
        currentSeconds = Double(max(0, seekSeconds))
        if let ep = activeEpisode {
            durationSeconds = Double(max(30, ep.durationSeconds))
            if let streamURL = ep.streamURL {
                let newPlayer = AVPlayer(url: streamURL)
                if seekSeconds > 0 {
                    newPlayer.seek(to: CMTime(seconds: Double(seekSeconds), preferredTimescale: 600))
                }
                player = newPlayer
                isPlaying = true
                syncAVPlayerPlayState()
            } else {
                player?.pause()
                player = nil
                isPlaying = true
            }
        }
        persistCurrentCheckpoint()
    }

    private func switchEpisode(by delta: Int) {
        let next = currentEpisodeIndex + delta
        guard next >= 0, next < session.drama.totalEpisodes else { return }
        loadEpisode(index: next, seekSeconds: 0)
    }

    private func advanceOrPause() {
        if currentEpisodeIndex + 1 < session.drama.totalEpisodes {
            loadEpisode(index: currentEpisodeIndex + 1, seekSeconds: 0)
        } else {
            isPlaying = false
            syncAVPlayerPlayState()
        }
    }

    private func syncAVPlayerPlayState() {
        guard let player else { return }
        if isPlaying {
            player.playImmediately(atRate: playbackSpeed)
        } else {
            player.pause()
        }
    }

    private func persistCurrentCheckpoint() {
        viewModel.saveWatchProgress(
            drama: session.drama,
            episodeIndex: currentEpisodeIndex,
            positionSeconds: Int(currentSeconds)
        )
    }

    private func formatClock(_ seconds: Double) -> String {
        let total = max(0, Int(seconds.rounded()))
        return String(format: "%02d:%02d", total / 60, total % 60)
    }
}

private struct AVPlayerLayerView: UIViewControllerRepresentable {
    let player: AVPlayer

    func makeUIViewController(context: Context) -> AVPlayerViewController {
        let controller = AVPlayerViewController()
        controller.player = player
        controller.showsPlaybackControls = false
        controller.videoGravity = .resizeAspectFill
        return controller
    }

    func updateUIViewController(_ uiViewController: AVPlayerViewController, context: Context) {
        if uiViewController.player !== player {
            uiViewController.player = player
        }
    }
}
