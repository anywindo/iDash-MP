import SwiftUI

struct LegalScreen: View {
    var body: some View {
        LegalBrowser().navigationSubtitle(tr("legal.indexIntro", ["date": tr("legal.effectiveDate")]))
    }
}
