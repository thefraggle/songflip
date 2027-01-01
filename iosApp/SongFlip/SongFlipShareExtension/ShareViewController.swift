import UIKit
import Social
import MobileCoreServices
import UniformTypeIdentifiers
import CryptoKit
import SongFlipKit
import os

class ShareViewController: UIViewController {
    private static let logger = Logger(subsystem: "de.goork.songflip", category: "ShareExtension")

    private let engine = SongLinkEngine.shared
    private let activityIndicator = UIActivityIndicatorView(style: .large)
    private let statusLabel = UILabel()
    private let iconImageView = UIImageView()
    private let pickerContainerView = UIView()
    private var isPickerVisible = false
    private var delayTimer: DispatchWorkItem?
    private var activeWarmupTask: Task<Void, Never>?

    private struct TargetPlatformItem {
        let key: String
        let name: String
        let iconSystemName: String
        let assetName: String
        let color: UIColor
    }

    private let targetPlatforms: [TargetPlatformItem] = [
        TargetPlatformItem(key: "appleMusic", name: "Apple Music", iconSystemName: "music.note", assetName: "ic_apple_music", color: UIColor(red: 0.99, green: 0.24, blue: 0.27, alpha: 1.0)),
        TargetPlatformItem(key: "spotify", name: "Spotify", iconSystemName: "dot.radiowaves.left.and.right", assetName: "ic_spotify", color: UIColor(red: 0.11, green: 0.73, blue: 0.33, alpha: 1.0)),
        TargetPlatformItem(key: "youtubeMusic", name: "YouTube Music", iconSystemName: "play.circle.fill", assetName: "ic_youtube_music", color: UIColor(red: 1.0, green: 0.0, blue: 0.0, alpha: 1.0)),
        TargetPlatformItem(key: "tidal", name: "Tidal", iconSystemName: "waveform", assetName: "ic_tidal", color: UIColor(red: 0.0, green: 0.85, blue: 0.9, alpha: 1.0)),
        TargetPlatformItem(key: "deezer", name: "Deezer", iconSystemName: "music.quarternote.3", assetName: "ic_deezer", color: UIColor(red: 0.64, green: 0.22, blue: 1.0, alpha: 1.0)),
        TargetPlatformItem(key: "amazonMusic", name: "Amazon Music", iconSystemName: "cart.fill", assetName: "ic_amazon_music", color: UIColor(red: 0.15, green: 0.82, blue: 0.85, alpha: 1.0)),
        TargetPlatformItem(key: "soundcloud", name: "SoundCloud", iconSystemName: "cloud.fill", assetName: "ic_soundcloud", color: UIColor(red: 1.0, green: 0.33, blue: 0.0, alpha: 1.0)),
        TargetPlatformItem(key: "qobuz", name: "Qobuz", iconSystemName: "waveform.badge.magnifyingglass", assetName: "ic_qobuz", color: UIColor(red: 0.0, green: 0.45, blue: 0.82, alpha: 1.0)),
        TargetPlatformItem(key: "audiomack", name: "Audiomack", iconSystemName: "waveform.and.mic", assetName: "ic_audiomack", color: UIColor(red: 1.0, green: 0.635, blue: 0.0, alpha: 1.0)),
        TargetPlatformItem(key: "idagio", name: "Idagio", iconSystemName: "tuningfork", assetName: "ic_idagio", color: UIColor(red: 0.106, green: 0.212, blue: 0.365, alpha: 1.0)),
        TargetPlatformItem(key: "anghami", name: "Anghami", iconSystemName: "play.circle.fill", assetName: "ic_anghami", color: UIColor(red: 0.58, green: 0.16, blue: 0.83, alpha: 1.0))
    ]

    private func localizedText(for key: String, default defaultText: String) -> String {
        let val = LocalizationManager.string(for: key)
        return val == key ? defaultText : val
    }

    override func viewDidLoad() {
        super.viewDidLoad()
        setupUI()
        processSharedItem()
    }

    private func setupUI() {
        view.backgroundColor = UIColor(red: 0.027, green: 0.043, blue: 0.071, alpha: 0.95)

        let tapGesture = UITapGestureRecognizer(target: self, action: #selector(handleBackdropTap(_:)))
        tapGesture.cancelsTouchesInView = false
        view.addGestureRecognizer(tapGesture)

        iconImageView.translatesAutoresizingMaskIntoConstraints = false
        iconImageView.image = UIImage(named: "ic_songflip_logo") ?? UIImage(systemName: "music.note.list")
        iconImageView.contentMode = .scaleAspectFill
        iconImageView.layer.cornerRadius = 10
        iconImageView.clipsToBounds = true
        iconImageView.alpha = 0
        view.addSubview(iconImageView)

        activityIndicator.translatesAutoresizingMaskIntoConstraints = false
        activityIndicator.color = .white
        activityIndicator.startAnimating()
        activityIndicator.alpha = 0
        view.addSubview(activityIndicator)

        statusLabel.translatesAutoresizingMaskIntoConstraints = false
        statusLabel.textColor = .white
        statusLabel.font = .systemFont(ofSize: 15, weight: .semibold)
        statusLabel.text = localizedText(for: "share_redirecting", default: "SongFlip: Redirecting...")
        statusLabel.textAlignment = .center
        statusLabel.numberOfLines = 2
        statusLabel.alpha = 0
        view.addSubview(statusLabel)

        // Issue #210: 350ms threshold prevents UI flicker for instantaneous cache hits
        let workItem = DispatchWorkItem { [weak self] in
            guard let self = self, !self.isPickerVisible else { return }
            UIView.animate(withDuration: 0.2) {
                self.iconImageView.alpha = 1.0
                self.activityIndicator.alpha = 1.0
                self.statusLabel.alpha = 1.0
            }
        }
        delayTimer = workItem
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.35, execute: workItem)

        NSLayoutConstraint.activate([
            iconImageView.centerXAnchor.constraint(equalTo: view.centerXAnchor),
            iconImageView.centerYAnchor.constraint(equalTo: view.centerYAnchor, constant: -50),
            iconImageView.widthAnchor.constraint(equalToConstant: 44),
            iconImageView.heightAnchor.constraint(equalToConstant: 44),

            activityIndicator.centerXAnchor.constraint(equalTo: view.centerXAnchor),
            activityIndicator.topAnchor.constraint(equalTo: iconImageView.bottomAnchor, constant: 16),

            statusLabel.topAnchor.constraint(equalTo: activityIndicator.bottomAnchor, constant: 16),
            statusLabel.leadingAnchor.constraint(equalTo: view.leadingAnchor, constant: 24),
            statusLabel.trailingAnchor.constraint(equalTo: view.trailingAnchor, constant: -24)
        ])
    }

    @objc private func handleBackdropTap(_ gesture: UITapGestureRecognizer) {
        guard isPickerVisible else { return }
        let location = gesture.location(in: view)
        if !pickerContainerView.frame.contains(location) {
            self.extensionContext?.completeRequest(returningItems: nil, completionHandler: nil)
        }
    }

    private func processSharedItem() {
        guard let item = extensionContext?.inputItems.first as? NSExtensionItem,
              let attachments = item.attachments else {
            self.extensionContext?.completeRequest(returningItems: nil, completionHandler: nil)
            return
        }

        let defaults = UserDefaults(suiteName: "group.de.goork.songflip") ?? UserDefaults.standard
        let rawTarget = defaults.string(forKey: "target_platform") ?? "appleMusic"
        let validTargets = ["youtubeMusic", "appleMusic", "spotify", "tidal", "deezer", "amazonMusic", "soundcloud", "qobuz", "audiomack", "idagio", "anghami"]
        let targetPlatform = validTargets.contains(rawTarget) ? rawTarget : "appleMusic"
        let askEveryTime = defaults.bool(forKey: "ask_every_time")
        let customUrl = defaults.string(forKey: "custom_api_url") ?? ""
        let customToken = SharedKeychainStore.readOrMigrateString(
            account: SharedKeychainStore.accountCustomApiToken,
            legacyDefaults: defaults,
            legacyKey: "custom_api_token"
        )

        let handleUrl: (String) -> Void = { [weak self] urlString in
            guard let self = self else { return }
            let incomingPlatformKey = UrlUtils.shared.detectPlatform(url: urlString)?.key
            let isSamePlatform = incomingPlatformKey != nil && incomingPlatformKey == targetPlatform
            if askEveryTime || isSamePlatform {
                DispatchQueue.main.async {
                    self.showQuickPicker(
                        inputUrl: urlString,
                        customUrl: customUrl,
                        customToken: customToken
                    )
                }
            } else {
                self.resolveAndOpen(
                    inputUrl: urlString,
                    targetPlatform: targetPlatform,
                    customUrl: customUrl,
                    customToken: customToken
                )
            }
        }

        let extractString: (NSSecureCoding?) -> String? = { item in
            if let url = item as? URL {
                return url.absoluteString
            } else if let str = item as? String {
                return str
            } else if let nsStr = item as? NSString {
                return nsStr as String
            } else if let data = item as? Data, let str = String(data: data, encoding: .utf8) {
                return str
            }
            return nil
        }

        // 1. Prefer an explicit URL provider across all attachments
        if let urlProvider = attachments.first(where: { $0.hasItemConformingToTypeIdentifier(UTType.url.identifier) }) {
            urlProvider.loadItem(forTypeIdentifier: UTType.url.identifier, options: nil) { [weak self] (item, _) in
                if let extracted = extractString(item), !extracted.isEmpty {
                    let clean = UrlUtils.shared.extractCleanUrl(rawInput: extracted) ?? extracted
                    handleUrl(clean)
                } else {
                    DispatchQueue.main.async {
                        self?.extensionContext?.completeRequest(returningItems: nil, completionHandler: nil)
                    }
                }
            }
            return
        }

        // 2. Fall back to plain text provider
        if let textProvider = attachments.first(where: { $0.hasItemConformingToTypeIdentifier(UTType.plainText.identifier) }) {
            textProvider.loadItem(forTypeIdentifier: UTType.plainText.identifier, options: nil) { [weak self] (item, _) in
                if let extracted = extractString(item), !extracted.isEmpty {
                    let clean = UrlUtils.shared.extractCleanUrl(rawInput: extracted) ?? extracted
                    handleUrl(clean)
                } else {
                    DispatchQueue.main.async {
                        self?.extensionContext?.completeRequest(returningItems: nil, completionHandler: nil)
                    }
                }
            }
            return
        }

        self.extensionContext?.completeRequest(returningItems: nil, completionHandler: nil)
    }

    private func showQuickPicker(
        inputUrl: String,
        customUrl: String,
        customToken: String
    ) {
        delayTimer?.cancel()
        delayTimer = nil
        isPickerVisible = true
        iconImageView.isHidden = true
        activityIndicator.stopAnimating()
        statusLabel.isHidden = true

        pickerContainerView.subviews.forEach { $0.removeFromSuperview() }
        pickerContainerView.translatesAutoresizingMaskIntoConstraints = false
        pickerContainerView.backgroundColor = UIColor(red: 0.12, green: 0.12, blue: 0.15, alpha: 0.98)
        pickerContainerView.layer.cornerRadius = 20
        pickerContainerView.layer.borderWidth = 1
        pickerContainerView.layer.borderColor = UIColor(white: 1.0, alpha: 0.12).cgColor
        pickerContainerView.clipsToBounds = true
        view.addSubview(pickerContainerView)

        let contentStack = UIStackView()
        contentStack.translatesAutoresizingMaskIntoConstraints = false
        contentStack.axis = .vertical
        contentStack.spacing = 10
        contentStack.alignment = .fill
        contentStack.isLayoutMarginsRelativeArrangement = true
        contentStack.layoutMargins = UIEdgeInsets(top: 18, left: 16, bottom: 12, right: 16)
        pickerContainerView.addSubview(contentStack)

        // Header Title
        let titleLabel = UILabel()
        titleLabel.text = localizedText(for: "quick_picker_title", default: "Open with …")
        titleLabel.font = .systemFont(ofSize: 18, weight: .bold)
        titleLabel.textColor = .white
        titleLabel.textAlignment = .center
        contentStack.addArrangedSubview(titleLabel)

        // Preview snippet
        let urlSnippetLabel = UILabel()
        urlSnippetLabel.text = inputUrl.trimmingCharacters(in: .whitespacesAndNewlines)
        urlSnippetLabel.font = .systemFont(ofSize: 11, weight: .regular)
        urlSnippetLabel.textColor = .lightGray
        urlSnippetLabel.textAlignment = .center
        urlSnippetLabel.lineBreakMode = .byTruncatingMiddle
        contentStack.addArrangedSubview(urlSnippetLabel)

        contentStack.setCustomSpacing(14, after: urlSnippetLabel)

        // Universal Link (songflip.link) Quick Action (#254)
        let defaults = UserDefaults(suiteName: "group.de.goork.songflip") ?? UserDefaults.standard
        let isProUser = isProActive(defaults: defaults)
        let universalBtn = UIButton(type: .system)
        universalBtn.translatesAutoresizingMaskIntoConstraints = false
        universalBtn.heightAnchor.constraint(equalToConstant: 48).isActive = true
        universalBtn.backgroundColor = UIColor(red: 0.11, green: 0.73, blue: 0.33, alpha: 0.16)
        universalBtn.layer.cornerRadius = 12
        universalBtn.layer.borderWidth = 1
        universalBtn.layer.borderColor = UIColor(red: 0.11, green: 0.73, blue: 0.33, alpha: 0.45).cgColor

        let uRow = UIStackView()
        uRow.translatesAutoresizingMaskIntoConstraints = false
        uRow.axis = .horizontal
        uRow.spacing = 10
        uRow.alignment = .center
        uRow.isUserInteractionEnabled = false

        let uIconBox = UIView()
        uIconBox.translatesAutoresizingMaskIntoConstraints = false
        uIconBox.backgroundColor = UIColor(red: 0.11, green: 0.73, blue: 0.33, alpha: 0.25)
        uIconBox.layer.cornerRadius = 8
        uIconBox.widthAnchor.constraint(equalToConstant: 32).isActive = true
        uIconBox.heightAnchor.constraint(equalToConstant: 32).isActive = true

        let uIcon = UIImageView(image: UIImage(systemName: "globe"))
        uIcon.translatesAutoresizingMaskIntoConstraints = false
        uIcon.tintColor = UIColor(red: 0.11, green: 0.73, blue: 0.33, alpha: 1.0)
        uIcon.contentMode = .scaleAspectFit
        uIconBox.addSubview(uIcon)
        NSLayoutConstraint.activate([
            uIcon.centerXAnchor.constraint(equalTo: uIconBox.centerXAnchor),
            uIcon.centerYAnchor.constraint(equalTo: uIconBox.centerYAnchor),
            uIcon.widthAnchor.constraint(equalToConstant: 18),
            uIcon.heightAnchor.constraint(equalToConstant: 18)
        ])
        uRow.addArrangedSubview(uIconBox)

        let uTextStack = UIStackView()
        uTextStack.axis = .vertical
        uTextStack.spacing = 1
        let uTitle = UILabel()
        uTitle.text = localizedText(for: "quick_picker_universal_link", default: "Universal Link (songflip.link)")
        uTitle.font = .systemFont(ofSize: 14, weight: .bold)
        uTitle.textColor = .white
        let uSub = UILabel()
        uSub.text = localizedText(for: "quick_picker_universal_link_subtitle", default: "Copy & share one link for all platforms")
        uSub.font = .systemFont(ofSize: 11, weight: .regular)
        uSub.textColor = UIColor(white: 0.78, alpha: 1.0)
        uTextStack.addArrangedSubview(uTitle)
        uTextStack.addArrangedSubview(uSub)
        uRow.addArrangedSubview(uTextStack)

        let uSpacer = UIView()
        uSpacer.isUserInteractionEnabled = false
        uRow.addArrangedSubview(uSpacer)

        if isProUser || FlipCoordinator.purchasesEnabled {
            if !isProUser {
                let proStack = UIStackView()
                proStack.axis = .horizontal
                proStack.alignment = .center
                proStack.spacing = 4
                proStack.isUserInteractionEnabled = false

                let crownIcon = UIImageView(image: UIImage(systemName: "crown.fill"))
                crownIcon.translatesAutoresizingMaskIntoConstraints = false
                crownIcon.tintColor = UIColor(red: 0.984, green: 0.749, blue: 0.141, alpha: 1.0)
                crownIcon.contentMode = .scaleAspectFit
                crownIcon.widthAnchor.constraint(equalToConstant: 12).isActive = true
                crownIcon.heightAnchor.constraint(equalToConstant: 12).isActive = true

                let proBadge = UILabel()
                proBadge.text = "PRO"
                proBadge.font = .systemFont(ofSize: 10, weight: .bold)
                proBadge.textColor = UIColor(red: 0.11, green: 0.73, blue: 0.33, alpha: 1.0)

                proStack.addArrangedSubview(crownIcon)
                proStack.addArrangedSubview(proBadge)
                uRow.addArrangedSubview(proStack)
            } else {
                let shareIcon = UIImageView(image: UIImage(systemName: "square.and.arrow.up"))
                shareIcon.translatesAutoresizingMaskIntoConstraints = false
                shareIcon.tintColor = UIColor(red: 0.11, green: 0.73, blue: 0.33, alpha: 1.0)
                shareIcon.contentMode = .scaleAspectFit
                shareIcon.widthAnchor.constraint(equalToConstant: 16).isActive = true
                shareIcon.heightAnchor.constraint(equalToConstant: 16).isActive = true
                uRow.addArrangedSubview(shareIcon)
            }

            universalBtn.addSubview(uRow)
            NSLayoutConstraint.activate([
                uRow.leadingAnchor.constraint(equalTo: universalBtn.leadingAnchor, constant: 12),
                uRow.trailingAnchor.constraint(equalTo: universalBtn.trailingAnchor, constant: -12),
                uRow.centerYAnchor.constraint(equalTo: universalBtn.centerYAnchor)
            ])

            universalBtn.addAction(UIAction { [weak self] _ in
                guard let self = self else { return }
                UIImpactFeedbackGenerator(style: .medium).impactOccurred()
                if isProUser {
                    self.shareUniversalLinkFromPicker(inputUrl: inputUrl)
                } else {
                    self.openApp(urlString: "songflip://paywall?source=share_extension_universal")
                }
            }, for: .touchUpInside)
            contentStack.addArrangedSubview(universalBtn)
        }

        // Scrollable Service Buttons container (prevents overflow on smaller screens / landscape)
        let scrollView = UIScrollView()
        scrollView.translatesAutoresizingMaskIntoConstraints = false
        scrollView.showsVerticalScrollIndicator = true
        let buttonsStack = UIStackView()
        buttonsStack.translatesAutoresizingMaskIntoConstraints = false
        buttonsStack.axis = .vertical
        buttonsStack.spacing = 10
        buttonsStack.alignment = .fill
        scrollView.addSubview(buttonsStack)
        NSLayoutConstraint.activate([
            buttonsStack.topAnchor.constraint(equalTo: scrollView.contentLayoutGuide.topAnchor),
            buttonsStack.leadingAnchor.constraint(equalTo: scrollView.contentLayoutGuide.leadingAnchor),
            buttonsStack.trailingAnchor.constraint(equalTo: scrollView.contentLayoutGuide.trailingAnchor),
            buttonsStack.bottomAnchor.constraint(equalTo: scrollView.contentLayoutGuide.bottomAnchor),
            buttonsStack.widthAnchor.constraint(equalTo: scrollView.frameLayoutGuide.widthAnchor)
        ])
        let maxScrollHeight = scrollView.heightAnchor.constraint(lessThanOrEqualToConstant: 440)
        maxScrollHeight.priority = .defaultHigh
        maxScrollHeight.isActive = true
        let contentHeightConstraint = scrollView.heightAnchor.constraint(equalTo: buttonsStack.heightAnchor)
        contentHeightConstraint.priority = .defaultLow
        contentHeightConstraint.isActive = true
        contentStack.addArrangedSubview(scrollView)

        // Service Buttons (filtered by user Quick Picker preferences if >= 2 valid entries)
        let allowedPlatformKeys: Set<String> = Set(
            (defaults.string(forKey: "quick_picker_platforms") ?? "")
                .split(separator: ",")
                .map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }
                .filter { !$0.isEmpty }
        )
        let filteredPlatforms = targetPlatforms.filter { allowedPlatformKeys.contains($0.key) }
        let visiblePlatforms = filteredPlatforms.count >= 2 ? filteredPlatforms : targetPlatforms
        for platform in visiblePlatforms {
            let button = UIButton(type: .system)
            button.translatesAutoresizingMaskIntoConstraints = false
            button.heightAnchor.constraint(equalToConstant: 44).isActive = true
            button.backgroundColor = UIColor(red: 0.118, green: 0.161, blue: 0.231, alpha: 1.0)
            button.layer.cornerRadius = 12
            button.layer.borderWidth = 1
            button.layer.borderColor = UIColor(white: 1.0, alpha: 0.10).cgColor

            let rowStack = UIStackView()
            rowStack.translatesAutoresizingMaskIntoConstraints = false
            rowStack.axis = .horizontal
            rowStack.spacing = 12
            rowStack.alignment = .center
            rowStack.isUserInteractionEnabled = false

            // Icon container
            let iconContainer = UIView()
            iconContainer.translatesAutoresizingMaskIntoConstraints = false
            iconContainer.backgroundColor = platform.color.withAlphaComponent(0.18)
            iconContainer.layer.cornerRadius = 8
            iconContainer.widthAnchor.constraint(equalToConstant: 32).isActive = true
            iconContainer.heightAnchor.constraint(equalToConstant: 32).isActive = true

            let iconView = UIImageView()
            if let brandImg = UIImage(named: platform.assetName)?.withRenderingMode(.alwaysOriginal) {
                iconView.image = brandImg
            } else {
                iconView.image = UIImage(systemName: platform.iconSystemName)
                iconView.tintColor = platform.color
            }
            iconView.translatesAutoresizingMaskIntoConstraints = false
            iconView.contentMode = .scaleAspectFit
            iconContainer.addSubview(iconView)
            NSLayoutConstraint.activate([
                iconView.centerXAnchor.constraint(equalTo: iconContainer.centerXAnchor),
                iconView.centerYAnchor.constraint(equalTo: iconContainer.centerYAnchor),
                iconView.widthAnchor.constraint(equalToConstant: 20),
                iconView.heightAnchor.constraint(equalToConstant: 20)
            ])

            rowStack.addArrangedSubview(iconContainer)

            let nameLabel = UILabel()
            nameLabel.text = platform.name
            nameLabel.font = .systemFont(ofSize: 15, weight: .semibold)
            nameLabel.textColor = .white
            rowStack.addArrangedSubview(nameLabel)

            let spacer = UIView()
            spacer.isUserInteractionEnabled = false
            rowStack.addArrangedSubview(spacer)

            let arrowView = UIImageView(image: UIImage(systemName: "arrow.up.right"))
            arrowView.translatesAutoresizingMaskIntoConstraints = false
            arrowView.tintColor = .systemGray
            arrowView.contentMode = .scaleAspectFit
            arrowView.widthAnchor.constraint(equalToConstant: 14).isActive = true
            arrowView.heightAnchor.constraint(equalToConstant: 14).isActive = true
            rowStack.addArrangedSubview(arrowView)

            button.addSubview(rowStack)
            NSLayoutConstraint.activate([
                rowStack.leadingAnchor.constraint(equalTo: button.leadingAnchor, constant: 12),
                rowStack.trailingAnchor.constraint(equalTo: button.trailingAnchor, constant: -12),
                rowStack.centerYAnchor.constraint(equalTo: button.centerYAnchor)
            ])

            button.addAction(UIAction { [weak self] _ in
                guard let self = self else { return }
                UIImpactFeedbackGenerator(style: .medium).impactOccurred()
                self.isPickerVisible = false
                self.pickerContainerView.removeFromSuperview()
                self.iconImageView.isHidden = false
                self.activityIndicator.startAnimating()
                self.statusLabel.isHidden = false
                self.statusLabel.text = self.localizedText(for: "share_redirecting", default: "SongFlip: Redirecting...")
                self.resolveAndOpen(
                    inputUrl: inputUrl,
                    targetPlatform: platform.key,
                    customUrl: customUrl,
                    customToken: customToken
                )
            }, for: .touchUpInside)

            buttonsStack.addArrangedSubview(button)
        }

        // Cancel Button
        let cancelButton = UIButton(type: .system)
        cancelButton.translatesAutoresizingMaskIntoConstraints = false
        cancelButton.heightAnchor.constraint(equalToConstant: 38).isActive = true
        cancelButton.setTitle(localizedText(for: "btn_cancel", default: "Cancel"), for: .normal)
        cancelButton.setTitleColor(.systemGray, for: .normal)
        cancelButton.titleLabel?.font = .systemFont(ofSize: 14, weight: .medium)
        cancelButton.addAction(UIAction { [weak self] _ in
            self?.extensionContext?.completeRequest(returningItems: nil, completionHandler: nil)
        }, for: .touchUpInside)
        contentStack.addArrangedSubview(cancelButton)

        NSLayoutConstraint.activate([
            pickerContainerView.centerXAnchor.constraint(equalTo: view.centerXAnchor),
            pickerContainerView.centerYAnchor.constraint(equalTo: view.centerYAnchor),
            pickerContainerView.widthAnchor.constraint(equalTo: view.widthAnchor, constant: -36),
            pickerContainerView.widthAnchor.constraint(lessThanOrEqualToConstant: 380),
            pickerContainerView.heightAnchor.constraint(lessThanOrEqualTo: view.safeAreaLayoutGuide.heightAnchor, constant: -32),

            contentStack.topAnchor.constraint(equalTo: pickerContainerView.topAnchor),
            contentStack.leadingAnchor.constraint(equalTo: pickerContainerView.leadingAnchor),
            contentStack.trailingAnchor.constraint(equalTo: pickerContainerView.trailingAnchor),
            contentStack.bottomAnchor.constraint(equalTo: pickerContainerView.bottomAnchor)
        ])
    }

    private func ensureAptabaseInitialized() {
        if AptabaseClient.shared.isInitialized { return }
        let isDebug: Bool = {
            #if DEBUG
            return true
            #else
            return Bundle.main.appStoreReceiptURL?.lastPathComponent == "sandboxReceipt"
            #endif
        }()
        let appVersion = Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "unknown"
        let buildNumber = Bundle.main.infoDictionary?["CFBundleVersion"] as? String ?? "0"
        let osVersion = UIDevice.current.systemVersion
        let locale = Locale.current.identifier

        let aptabaseKey = Bundle.main.infoDictionary?["APTABASE_APP_KEY"] as? String ?? ""
        let rawHost = (Bundle.main.infoDictionary?["APTABASE_HOST"] as? String)?
            .trimmingCharacters(in: .whitespacesAndNewlines)
            .replacingOccurrences(of: "\\/", with: "/") ?? ""
        let aptabaseHost: String
        if rawHost.hasPrefix("https://") || rawHost.hasPrefix("http://") {
            aptabaseHost = rawHost
        } else if rawHost == "https:" || rawHost == "http:" || rawHost.hasPrefix("$(") || rawHost.isEmpty {
            aptabaseHost = "https://api.aptabase.com"
        } else {
            aptabaseHost = rawHost
        }

        let normalizeUrl: (String) -> String = { key in
            let raw = (Bundle.main.infoDictionary?[key] as? String)?
                .trimmingCharacters(in: .whitespacesAndNewlines)
                .replacingOccurrences(of: "\\/", with: "/") ?? ""
            guard (raw.hasPrefix("https://") || raw.hasPrefix("http://")), !raw.hasPrefix("$(") else {
                return ""
            }
            return raw
        }
        EngineConfig.shared.configureBackend(
            cacheBaseUrl: normalizeUrl("SONGFLIP_BACKEND_CACHE_URL"),
            webBaseUrl: normalizeUrl("SONGFLIP_BACKEND_WEB_URL")
        )

        #if DEBUG
        if aptabaseKey.isEmpty {
            Self.logger.error("[ShareExtension] APTABASE_APP_KEY missing in Info.plist! Check Config.xcconfig")
        }
        #endif

        let sharedDefaults = UserDefaults(suiteName: "group.de.goork.songflip") ?? .standard
        let telemetryOptIn = sharedDefaults.object(forKey: "telemetry_enabled") as? Bool ?? true
        AptabaseClient.shared.setEnabled(enabled: telemetryOptIn)

        AptabaseClient.shared.doInit(
            appKey: aptabaseKey,
            host: aptabaseHost,
            osName: "iOS",
            osVersion: osVersion,
            locale: locale,
            appVersion: appVersion,
            appBuildNumber: buildNumber,
            isDebug: isDebug
        )
    }

    private func isProActive(defaults: UserDefaults) -> Bool {
        return SharedKeychainStore.isProActive(legacyDefaults: defaults)
    }

    private func resolveAndOpen(
        inputUrl: String,
        targetPlatform: String,
        customUrl: String,
        customToken: String
    ) {
        Task {
            let outcome: FlipExecutionOutcome = await withTaskGroup(of: FlipExecutionOutcome?.self) { group in
                group.addTask {
                    await FlipCoordinator.shared.executeFlip(
                        FlipExecutionRequest(
                            inputUrl: inputUrl,
                            targetPlatformOverride: targetPlatform,
                            customApiUrlOverride: customUrl,
                            customApiTokenOverride: customToken
                        )
                    )
                }
                group.addTask {
                    try? await Task.sleep(nanoseconds: 14_000_000_000)
                    return nil
                }
                if let first = await group.next(), let resolvedOutcome = first {
                    group.cancelAll()
                    return resolvedOutcome
                }
                group.cancelAll()
                return FlipExecutionOutcome(
                    action: .failure(
                        reason: LocalizationManager.string(for: "error_generic"),
                        errorReason: "timeout",
                        errorDetail: "ShareExtension timeout"
                    ),
                    targetPlatform: targetPlatform,
                    primaryUrl: nil,
                    fallbackUrl: nil
                )
            }
            let action = outcome.action

            if case .openResolved(let targetUrl, _, let platformKey, let title, let artist, let isAlbum, _, _, let thumb) = action {
                _ = try? await self.engine.cache.addHistoryEntry(
                    sourceUrl: inputUrl,
                    targetPlatformKey: platformKey,
                    targetUrl: targetUrl,
                    title: title ?? LocalizationManager.string(for: "unknown_song"),
                    artist: artist,
                    isAlbum: isAlbum,
                    thumbnailUrl: thumb,
                    currentTimeMs: Int64(Date().timeIntervalSince1970 * 1000),
                    isAcoustic: false
                )
            }

            await MainActor.run {
                self.delayTimer?.cancel()
                self.delayTimer = nil

                switch action {
                case .openResolved(let targetUrl, _, let platformKey, let title, _, _, let isSearchFallback, _, _):
                    if isSearchFallback {
                        let cleanKey = platformKey.components(separatedBy: "_").first ?? platformKey
                        let platformName = MusicPlatform.companion.fromKey(key: cleanKey).displayName
                        let format = self.localizedText(
                            for: "redirect_search_fallback_toast",
                            default: "🔍 No direct match on %@ – opening search…"
                        )
                        self.statusLabel.text = String(format: format, platformName)
                    } else if let title = title {
                        self.statusLabel.text = "🎵 \(title)"
                    }
                    self.openApp(
                        urlString: outcome.primaryUrl?.absoluteString ?? targetUrl,
                        fallbackUrlString: outcome.fallbackUrl?.absoluteString
                    )

                case .openPodcast(let targetUrl, let nativeAppUri, _):
                    self.statusLabel.text = self.localizedText(for: "podcast_badge", default: "Podcast")
                    let targetUri = nativeAppUri ?? targetUrl
                    let fallbackUri = nativeAppUri != nil ? targetUrl : nil
                    self.openApp(urlString: targetUri, fallbackUrlString: fallbackUri)

                case .showPlaylistNotice(let originalUrl):
                    self.statusLabel.text = self.localizedText(for: "playlist_share_opening", default: "Playlist: Opening converter...")
                    let strictAllowed = CharacterSet.urlQueryAllowed.subtracting(CharacterSet(charactersIn: "&=+?#"))
                    if let encoded = originalUrl.addingPercentEncoding(withAllowedCharacters: strictAllowed) {
                        self.openApp(urlString: "songflip://playlist?url=\(encoded)", fallbackUrlString: originalUrl)
                    } else {
                        self.openApp(urlString: originalUrl)
                    }

                case .preRelease(let targetUrl, let originalUrl, _):
                    self.statusLabel.text = self.localizedText(for: "redirect_search_fallback_toast", default: "Pre-release: Opening search...")
                    self.openApp(urlString: targetUrl, fallbackUrlString: originalUrl)

                case .showPodcastNotice(let originalUrl, _):
                    self.statusLabel.text = self.localizedText(for: "podcast_share_opening", default: "Podcast: Opening original...")
                    self.openApp(urlString: originalUrl)

                case .unsupportedEntity(let originalUrl, let entityType):
                    if entityType == "unsupported_music_service",
                       let service = UrlUtils.shared.detectUnsupportedKnownMusicService(url: originalUrl.isEmpty ? inputUrl : originalUrl) {
                        let format = self.localizedText(for: "unsupported_music_service_toast", default: "%@ is not supported yet.")
                        self.statusLabel.text = String(format: format, service)
                        DispatchQueue.main.asyncAfter(deadline: .now() + 1.2) {
                            self.openApp(urlString: originalUrl)
                        }
                    } else if entityType == "unsupported_domain" {
                        self.statusLabel.text = self.localizedText(
                            for: "unsupported_domain_toast",
                            default: "Not a supported streaming link – use Listen & Flip to identify music in videos."
                        )
                        DispatchQueue.main.asyncAfter(deadline: .now() + 1.2) {
                            self.openApp(urlString: originalUrl)
                        }
                    } else {
                        self.openApp(urlString: originalUrl)
                    }

                case .failure:
                    self.statusLabel.text = self.localizedText(for: "share_error_failed", default: "Could not redirect link.")
                    let trimmedInput = inputUrl.trimmingCharacters(in: .whitespacesAndNewlines)
                    if let fallbackUrl = URL(string: trimmedInput),
                       fallbackUrl.scheme == "http" || fallbackUrl.scheme == "https" {
                        self.openApp(urlString: fallbackUrl.absoluteString)
                    } else {
                        DispatchQueue.main.asyncAfter(deadline: .now() + 1.5) {
                            self.completeExtension()
                        }
                    }
                }
            }
        }
    }

    private func shareUniversalLinkFromPicker(inputUrl: String) {
        ensureAptabaseInitialized()
        isPickerVisible = false
        pickerContainerView.removeFromSuperview()
        iconImageView.isHidden = false
        activityIndicator.startAnimating()
        statusLabel.isHidden = false
        statusLabel.text = localizedText(for: "share_universal_link_copied", default: "Universal SongFlip link copied!")

        Task {
            let defaults = UserDefaults(suiteName: "group.de.goork.songflip") ?? UserDefaults.standard
            let canonical: String
            if UrlUtils.shared.isShortLinkDomain(url: inputUrl) {
                canonical = (try? await engine.resolveCanonicalUrl(url: inputUrl)) ?? inputUrl
            } else {
                canonical = inputUrl
            }

            let isPlaylistShare = UrlUtils.shared.isPlaylistUrl(url: canonical) || UrlUtils.shared.extractSongFlipPlaylistId(rawUrl: canonical) != nil
            let rawTarget = defaults.string(forKey: "target_platform") ?? "appleMusic"
            let isProUser = SharedKeychainStore.isProActive(legacyDefaults: defaults)
            let shareUrlString: String
            if isPlaylistShare {
                shareUrlString = UrlUtils.shared.buildPlaylistWebShareUrl(rawUrl: canonical, targetPlatformKey: rawTarget)
            } else {
                let normalized = UrlUtils.shared.normalizeUrl(url: canonical).trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
                let digest = SHA256.hash(data: Data(normalized.utf8))
                let shortId = String(digest.map { String(format: "%02x", $0) }.joined().prefix(12))
                shareUrlString = "https://songflip.link/s/\(shortId)"
            }

            let authToken = SharedKeychainStore.readOrMigrateString(
                account: SharedKeychainStore.accountProAuthToken,
                legacyDefaults: defaults,
                legacyKey: "pro_auth_token"
            )
            let warmupTask = Task.detached(priority: .utility) { [engine] in
                if isPlaylistShare {
                    let maxTracks: Int32 = isProUser ? ProLimits.shared.MAX_PRO_PLAYLIST_TRACKS : ProLimits.shared.MAX_FREE_PLAYLIST_TRACKS
                    _ = try? await PlaylistConverterEngine.companion.shared.convertPlaylistOrThrow(
                        url: canonical,
                        targetPlatformKey: rawTarget,
                        isPro: isProUser,
                        maxTracks: maxTracks,
                        authToken: authToken.isEmpty ? nil : authToken,
                        forceRefresh: false
                    )
                } else {
                    await FlipCoordinator.shared.warmupUniversalShare(
                        rawUrl: canonical,
                        authToken: authToken
                    )
                }
                _ = engine
            }
            await MainActor.run {
                self.activeWarmupTask = warmupTask
            }

            // Give warmup up to 1.8s before presenting the share sheet so the /s/ link is already live.
            await withTaskGroup(of: Void.self) { group in
                group.addTask {
                    await warmupTask.value
                }
                group.addTask {
                    try? await Task.sleep(nanoseconds: 1_800_000_000)
                }
                await group.next()
                group.cancelAll()
            }

            await MainActor.run {
                UIPasteboard.general.string = shareUrlString
                AptabaseClient.shared.trackSharePageGenerated(target: "share_extension_quick_picker")
                self.activityIndicator.stopAnimating()
                self.activityIndicator.isHidden = true

                guard let shareUrl = URL(string: shareUrlString) else {
                    self.completeExtension()
                    return
                }
                let activityVC = UIActivityViewController(activityItems: [shareUrl], applicationActivities: nil)
                activityVC.completionWithItemsHandler = { [weak self] _, _, _, _ in
                    self?.completeExtension()
                }
                if let popover = activityVC.popoverPresentationController {
                    popover.sourceView = self.view
                    popover.sourceRect = CGRect(x: self.view.bounds.midX, y: self.view.bounds.midY, width: 0, height: 0)
                    popover.permittedArrowDirections = []
                }
                self.present(activityVC, animated: true)
            }
        }
    }

    private func completeExtension() {
        let warmupTask = self.activeWarmupTask
        self.activeWarmupTask = nil
        Task {
            if let warmupTask = warmupTask {
                await withTaskGroup(of: Void.self) { group in
                    group.addTask {
                        await warmupTask.value
                    }
                    group.addTask {
                        try? await Task.sleep(nanoseconds: 3_000_000_000)
                    }
                    await group.next()
                    group.cancelAll()
                }
            }
            _ = try? await AptabaseClient.shared.flush(timeoutMs: 1500)
            await MainActor.run {
                self.extensionContext?.completeRequest(returningItems: nil, completionHandler: nil)
            }
        }
    }

    private func isSafeUrlToOpen(_ url: URL) -> Bool {
        let scheme = url.scheme?.lowercased() ?? ""
        if scheme == "https" {
            return UrlUtils.shared.isSafeTargetUrl(url: url.absoluteString)
        }
        if scheme == "songflip" {
            return true
        }
        let allowedNativeSchemes: Set<String> = [
            "music", "youtubemusic", "spotify", "tidal", "deezer",
            "amznmp3", "soundcloud", "bandcamp", "qobuz", "qobuzapp", "beatport",
            "audiomack", "idagio", "anghami", "demus", "yattee",
            "marvispro", "marvis", "soor", "joitunes"
        ]
        return allowedNativeSchemes.contains(scheme)
    }

    private func openApp(urlString: String, fallbackUrlString: String? = nil) {
        guard let url = URL(string: urlString), isSafeUrlToOpen(url) else {
            if let fallback = fallbackUrlString, let fallbackUrl = URL(string: fallback), isSafeUrlToOpen(fallbackUrl) {
                openApp(urlString: fallback)
            } else {
                completeExtension()
            }
            return
        }

        var responder: UIResponder? = self
        var application: UIApplication?
        while responder != nil {
            if let app = responder as? UIApplication {
                application = app
                break
            }
            responder = responder?.next
        }

        guard let app = application else {
            completeExtension()
            return
        }

        app.open(url, options: [:]) { [weak self] success in
            if !success,
               let fallback = fallbackUrlString,
               let fallbackUrl = URL(string: fallback),
               fallback != urlString,
               self?.isSafeUrlToOpen(fallbackUrl) == true {
                app.open(fallbackUrl, options: [:]) { _ in
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.3) {
                        self?.completeExtension()
                    }
                }
            } else {
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.3) {
                    self?.completeExtension()
                }
            }
        }
    }
}

extension SongLinkEngine {
    public nonisolated static let shared = SongLinkEngine.companion.shared
}
