let cached = null

/** 自定义导航栏的尺寸（px）：top 状态栏高度，height 导航栏高度，right 右侧要让出的宽度（微信胶囊按钮） */
export function navBar() {
  if (cached) return cached
  const info = uni.getSystemInfoSync()
  const top = info.statusBarHeight || 0
  let height = 44
  let right = 16
  // #ifdef MP-WEIXIN
  const menu = uni.getMenuButtonBoundingClientRect()
  if (menu?.height) {
    height = (menu.top - top) * 2 + menu.height
    right = info.windowWidth - menu.left + 8
  }
  // #endif
  cached = { top, height, right }
  return cached
}
