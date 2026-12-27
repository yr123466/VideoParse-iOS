import XCTest
final class Tablet: XCTestCase {
    @MainActor func testLayout() {
        let app = XCUIApplication()
        app.launchArguments = ["-disclaimer_accepted", "YES", "-AppleLanguages", "(zh-Hans)"]
        app.launch()
        let device = XCUIDevice.shared
        for direction in [UIDeviceOrientation.portrait, UIDeviceOrientation.landscapeLeft] {
            device.orientation = direction
            let parse = app.buttons["开始解析"].firstMatch
            XCTAssertTrue(parse.waitForExistence(timeout: 18))
            let wide = direction == .landscapeLeft
            let window = app.windows.firstMatch
            let orientation = XCTNSPredicateExpectation(predicate: NSPredicate { item,_ in
                guard let frame = (item as? XCUIElement)?.frame else { return false }
                return !frame.isEmpty && (frame.width > frame.height) == wide
            }, object: window)
            wait(for: [orientation],timeout: 10)
            let frame = window.frame
            XCTAssertEqual(frame.width > frame.height, direction == .landscapeLeft)
            XCTAssertTrue(frame.contains(parse.frame))
            let tool = app.buttons["本地解析"].firstMatch
            XCTAssertTrue(tool.waitForExistence(timeout: 6))
            XCTAssertTrue(tool.isHittable)
            let preview = app.descendants(matching: .any).matching(NSPredicate(format:"label CONTAINS %@", "作品预览")).firstMatch
            if frame.width >= 980 {
                XCTAssertTrue(preview.waitForExistence(timeout: 6))
                XCTAssertTrue(frame.contains(preview.frame))
                XCTAssertGreaterThan(preview.frame.midX,parse.frame.midX)
            }
            let shot = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
            shot.name = direction == .portrait ? "Portrait" : "Landscape"
            shot.lifetime = .keepAlways
            add(shot)
            tool.tap()
            let assistant = app.buttons["辅助"].firstMatch
            XCTAssertTrue(assistant.waitForExistence(timeout: 6))
            assistant.tap()
            let form = app.descendants(matching: .any).matching(identifier: "source-field").firstMatch
            if form.waitForExistence(timeout: 4) {
                form.tap()
                form.typeText("https://x.com/sample/status/123")
                XCTAssertTrue(app.buttons.matching(NSPredicate(format:"label CONTAINS %@", "线路一")).firstMatch.waitForExistence(timeout: 5) || app.staticTexts["线路一"].firstMatch.exists)
            } else { XCTFail("Missing source field") }
            XCTAssertTrue(app.webViews.count == 0)
            let buttons = app.buttons
            XCTAssertTrue(buttons["使用综合解析"].firstMatch.waitForExistence(timeout: 6))
            let current = app.debugDescription.lowercased()
            for text in ["clickdown", "akvideo", "ifphp.com", "yokiasoft", "fxtwitter", "odysphere"] {
                XCTAssertFalse(current.contains(text))
            }
            buttons["手动"].firstMatch.tap()
            XCTAssertTrue(buttons["检查媒体"].firstMatch.waitForExistence(timeout: 5))
            buttons["自动"].firstMatch.tap()
            XCTAssertTrue(buttons["开始自动解析"].firstMatch.waitForExistence(timeout: 5))
            XCTAssertFalse(buttons["开始自动解析"].firstMatch.isEnabled)
            buttons["关闭"].firstMatch.tap()
            if app.buttons["清空"].firstMatch.waitForExistence(timeout: 3) { app.buttons["清空"].firstMatch.tap() }
        }
    }
}
