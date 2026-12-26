<script setup lang="ts">
import { locale, setLocale, t } from '@/shared/i18n'
import { Button } from '@ui-sdk/vue/button'
</script>

<template>
  <div class="qb-shell">
    <a href="#main-content" class="qb-skip-link">{{ t.skipToContent }}</a>

    <header class="qb-shell-header">
      <div class="qb-shell-header__inner">
        <div class="qb-shell-brand">
          <span class="qb-shell-logo" aria-hidden="true">QB</span>
          <span class="qb-shell-name">QuickBite</span>
          <span class="qb-shell-workspace">{{ t.workspace }}</span>
        </div>

        <div class="qb-locale-group" role="group" :aria-label="t.language">
          <Button
            type="button"
            class="qb-locale-btn"
            :data-variant="locale === 'en' ? 'solid' : 'outline'"
            :aria-pressed="locale === 'en'"
            @click="setLocale('en')"
          >
            EN
          </Button>
          <Button
            type="button"
            class="qb-locale-btn"
            :data-variant="locale === 'zh' ? 'solid' : 'outline'"
            :aria-pressed="locale === 'zh'"
            @click="setLocale('zh')"
          >
            中文
          </Button>
        </div>
      </div>
    </header>

    <main id="main-content" class="qb-shell-main" tabindex="-1">
      <RouterView />
    </main>
  </div>
</template>
