import DefaultTheme from 'vitepress/theme'
import type { Theme } from 'vitepress'
import ScreenGallery from './components/ScreenGallery.vue'
import FeatureShowcase from './components/FeatureShowcase.vue'
import './custom.css'

const theme: Theme = {
  extends: DefaultTheme,
  enhanceApp({ app }) {
    app.component('ScreenGallery', ScreenGallery)
    app.component('FeatureShowcase', FeatureShowcase)
  },
}

export default theme
