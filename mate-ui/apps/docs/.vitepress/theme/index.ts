import DefaultTheme from 'vitepress/theme'
import type { Theme } from 'vitepress'
import ScreenGallery from './components/ScreenGallery.vue'
import FeatureShowcase from './components/FeatureShowcase.vue'
import EcosystemSection from './components/EcosystemSection.vue'
import './custom.css'

const theme: Theme = {
  extends: DefaultTheme,
  enhanceApp({ app }) {
    app.component('ScreenGallery', ScreenGallery)
    app.component('FeatureShowcase', FeatureShowcase)
    app.component('EcosystemSection', EcosystemSection)
  },
}

export default theme
