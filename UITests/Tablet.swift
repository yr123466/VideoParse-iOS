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
            let frame = app.windows.firstMatch.frame
            XCTAssertEqual(frame.width > frame.height, direction == .landscapeLeft)
            XCTAssertTrue(frame.contains(parse.frame))
            let tool = app.buttons["本地解析"].firstMatch
            XCTAssertTrue(tool.waitForExistence(timeout: 6))
            let shot = XCTAttachment(screenshot: app.screenshot())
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
            for text in ["clickdown", "akvideo", "ifphp.com", "yokiasoft"] {
                XCTAssertFalse(app.debugDescription.lowercased().contains(text))
            }
            app.buttons["关闭"].firstMatch.tap()
            if app.buttons["清空"].firstMatch.waitForExistence(timeout: 3) { app.buttons["清空"].firstMatch.tap() }
        }
    }
}
