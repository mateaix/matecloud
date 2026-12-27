import DefaultTheme from 'vitepress/theme'
import type { Theme } from 'vitepress'
import Layout from './Layout.vue'
import ScreenGallery from './components/ScreenGallery.vue'
import FeatureShowcase from './components/FeatureShowcase.vue'
import EcosystemSection from './components/EcosystemSection.vue'
import HomeLanding from './components/HomeLanding.vue'
import TagExplorer from './components/TagExplorer.vue'
import './custom.css'

const theme: Theme = {
  extends: DefaultTheme,
  Layout,
  enhanceApp({ app }) {
    app.component('ScreenGallery', ScreenGallery)
    app.component('FeatureShowcase', FeatureShowcase)
    app.component('EcosystemSection', EcosystemSection)
    app.component('HomeLanding', HomeLanding)
    app.component('TagExplorer', TagExplorer)
  },
}

export default theme
