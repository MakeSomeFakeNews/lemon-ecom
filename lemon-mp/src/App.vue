<script setup>
import { onLaunch } from '@dcloudio/uni-app'
import { applyTabBar } from '@/utils/tabbar'
import { loadSubscribeConfig } from '@/utils/subscribe'
import { ensureUser } from '@/store/user'

onLaunch(() => {
  applyTabBar()
  loadSubscribeConfig()
  // 尽早加载当前用户：直接打开子页面（分享、消息链接）时按钮权限依赖它
  ensureUser()
})
</script>

<style lang="scss">
/* 全局样式：页面背景、表单控件、按钮、底部操作栏、列表项。组件样式隔离，这里的类只在页面中有效 */
page {
  background: $l-bg;
  color: $l-text;
  font-size: 28rpx;
  line-height: 1.5;
  font-family: -apple-system, BlinkMacSystemFont, 'Helvetica Neue', 'PingFang SC', 'Microsoft YaHei', sans-serif;
}

.l-input {
  width: 100%;
  min-height: 84rpx;
  font-size: 28rpx;
  line-height: 84rpx;
}

.l-textarea {
  width: 100%;
  height: 200rpx;
  padding: 20rpx 0;
  box-sizing: border-box;
  font-size: 28rpx;
}

.l-placeholder {
  color: $l-text-4;
}

.l-btn {
  height: 88rpx;
  line-height: 88rpx;
  border-radius: $l-radius-m;
  font-size: 30rpx;
  font-weight: 600;
  color: #fff;
  background: $l-primary;
  border: none;
  &::after {
    border: none;
  }
  &:active {
    opacity: 0.85;
  }
  &[disabled] {
    opacity: 0.45;
    color: #fff !important;
    background: $l-primary !important;
  }
  /* 次要操作 */
  &--ghost {
    color: $l-primary;
    background: $l-primary-soft;
  }
  &--danger {
    color: $l-danger;
    background: $l-danger-soft;
  }
  &--default {
    color: $l-text;
    background: $l-fill;
  }
}

/* 底部固定操作栏：页面内容要留出 .l-footer-space 的高度 */
.l-footer {
  position: fixed;
  left: 0;
  right: 0;
  bottom: 0;
  z-index: 10;
  display: flex;
  gap: 20rpx;
  padding: 20rpx 24rpx calc(20rpx + env(safe-area-inset-bottom));
  background: #fff;
  box-shadow: 0 -4rpx 24rpx rgba(23, 41, 77, 0.06);
  .l-btn {
    flex: 1;
  }
}

.l-footer-space {
  height: calc(136rpx + env(safe-area-inset-bottom));
}

/* 列表项：标题 + 右侧标签，下面一行或多行说明；__foot 为底部的附加信息或操作 */
.l-item {
  margin: 20rpx 24rpx;
  padding: 28rpx;
  background: #fff;
  border-radius: $l-radius;
  box-shadow: $l-shadow;
  &:active {
    background: #fafbfd;
  }
  &__head {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 16rpx;
  }
  &__title {
    flex: 1;
    min-width: 0;
    font-size: 30rpx;
    font-weight: 600;
    overflow: hidden;
    white-space: nowrap;
    text-overflow: ellipsis;
  }
  &__desc {
    margin-top: 10rpx;
    font-size: 26rpx;
    line-height: 1.6;
    color: $l-text-2;
  }
  &__foot {
    display: flex;
    align-items: center;
    justify-content: space-between;
    margin-top: 20rpx;
    padding-top: 20rpx;
    border-top: 1rpx solid $l-border;
    font-size: 24rpx;
    color: $l-text-3;
  }
}

/* 顶部吸附的筛选区 */
.l-sticky {
  position: sticky;
  top: 0;
  z-index: 5;
  background: $l-bg;
  padding-bottom: 4rpx;
}

.l-muted {
  color: $l-text-3;
}

.l-link {
  color: $l-primary;
}

/* 数字：金额、数量 */
.l-num {
  font-family: $l-num;
  font-weight: 600;
}

.l-row {
  display: flex;
  align-items: center;
}

/* 指标格：一行多个「数字 + 名称」 */
.l-stats {
  display: flex;
  &__item {
    flex: 1;
    min-width: 0;
  }
  &__value {
    font-size: 34rpx;
    font-weight: 600;
    font-family: $l-num;
    color: $l-text;
  }
  &__label {
    margin-top: 2rpx;
    font-size: 24rpx;
    color: $l-text-3;
  }
}
</style>
