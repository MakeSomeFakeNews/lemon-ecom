<template>
  <l-popup :show="open" :title="title" height="80vh" @update:show="emit('close')">
    <view class="ss">
      <!-- l-search 是白底、自带外边距：在白色弹层中加边框，并抵消外边距 -->
      <view class="ss__search">
        <view class="ss__search-inner">
          <l-search :model-value="keyword" :placeholder="placeholder || t('common.searchPlaceholder')" focus @update:model-value="onInput" @search="searchNow" />
        </view>
      </view>
      <scroll-view scroll-y class="ss__list" @scrolltolower="onMore">
        <view v-if="emptyOption" class="ss__row" @click="emit('select', null)">
          <view class="ss__text"><view class="ss__name">{{ emptyOption }}</view></view>
          <l-icon v-if="!selectedId" name="check" :size="36" color="#1677ff" />
        </view>
        <view v-for="it in items" :key="it.id" class="ss__row" @click="emit('select', it)">
          <view v-if="thumb" class="ss__thumb"><l-thumb :src="it.image" :size="88" /></view>
          <view class="ss__text">
            <view class="ss__name">{{ it.title }}</view>
            <view v-if="it.sub" class="ss__sub">{{ it.sub }}</view>
          </view>
          <block v-if="multiple">
            <view v-if="counts[it.id]" class="ss__count">{{ counts[it.id] }}</view>
            <view v-else class="ss__add"><l-icon name="plus" :size="32" color="#1677ff" /></view>
          </block>
          <l-icon v-else-if="it.id === selectedId" name="check" :size="36" color="#1677ff" />
        </view>
        <view v-if="loading" class="ss__hint">{{ t('common.loading') }}</view>
        <l-empty v-else-if="!items.length && (keyword || !emptyOption)" icon="search" :text="keyword ? t('trade.form.notFound') : ''" />
        <view v-else-if="hasMore" class="ss__hint" @click="onMore">{{ t('common.moreHint') }}</view>
      </scroll-view>
      <view v-if="multiple" class="ss__done" @click="emit('close')">{{ pickedCount ? t('trade.form.doneN', { n: pickedCount }) : t('trade.form.done') }}</view>
    </view>
  </l-popup>
</template>

<script setup>
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { useI18n } from '@/locales'

/**
 * 底部搜索选择弹层（客户、业务员、商品等）：输入关键字后由父组件查询并传入 items [{ id, title, sub?, image? }]（image 为后端返回的图片地址）。
 * 打开时自动触发一次 search（关键字为 initial），输入时防抖触发 search；emptyOption 为第一项的文字（选择后 select(null)，如「默认」）。
 * 分页：hasMore 为 true 时滚动到底部触发 more（父组件按当前关键字加载下一页并追加到 items）。
 * multiple：选择后不关闭，可连续添加；counts { id: 已加入的数量文字 } 显示在对应的项上
 */
const props = defineProps({
  open: Boolean,
  title: String,
  placeholder: String,
  items: { type: Array, default: () => [] },
  loading: Boolean,
  emptyOption: String,
  /** 打开时的初始关键字 */
  initial: { type: String, default: '' },
  /** 还有下一页 */
  hasMore: Boolean,
  /** 当前选中的项 */
  selectedId: { type: [Number, String], default: null },
  /** 显示缩略图（没有图片的显示占位图标） */
  thumb: Boolean,
  multiple: Boolean,
  counts: { type: Object, default: () => ({}) }
})
const emit = defineEmits(['search', 'select', 'close', 'more'])
const { t } = useI18n()
const keyword = ref('')
const pickedCount = computed(() => Object.keys(props.counts).length)
let timer

function searchNow() {
  clearTimeout(timer)
  emit('search', keyword.value.trim())
}

function onInput(value) {
  keyword.value = value
  clearTimeout(timer)
  timer = setTimeout(searchNow, 400)
}

function onMore() {
  if (props.hasMore && !props.loading) emit('more')
}

onBeforeUnmount(() => clearTimeout(timer))

watch(
  () => props.open,
  (v) => {
    if (!v) return clearTimeout(timer)
    keyword.value = props.initial
    emit('search', props.initial)
  }
)
</script>

<style lang="scss">
.ss {
  display: flex;
  flex-direction: column;
  /* 弹层高度减去标题和底部留白，列表自己滚动（l-popup 不提供触底事件） */
  height: calc(80vh - 164rpx - env(safe-area-inset-bottom));
  &__search {
    flex-shrink: 0;
    height: 76rpx;
    margin-bottom: 8rpx;
    overflow: hidden;
    border: 2rpx solid $l-line;
    border-radius: $l-radius-m;
  }
  &__search-inner {
    margin: -20rpx -24rpx 0;
  }
  &__list {
    flex: 1;
    height: 0;
  }
  &__row {
    display: flex;
    align-items: center;
    min-height: 104rpx;
    padding: 18rpx 0;
    box-sizing: border-box;
    border-bottom: 1rpx solid $l-border;
    &:active {
      opacity: 0.6;
    }
  }
  &__thumb {
    margin-right: 20rpx;
  }
  &__text {
    flex: 1;
    min-width: 0;
    margin-right: 16rpx;
  }
  &__name {
    font-size: 28rpx;
    line-height: 40rpx;
    color: $l-text;
    word-break: break-word;
  }
  &__sub {
    margin-top: 4rpx;
    overflow: hidden;
    font-size: 24rpx;
    line-height: 34rpx;
    color: $l-text-3;
    white-space: nowrap;
    text-overflow: ellipsis;
  }
  &__add,
  &__count {
    flex-shrink: 0;
    display: flex;
    align-items: center;
    justify-content: center;
    min-width: 60rpx;
    height: 60rpx;
    border-radius: 30rpx;
    background: $l-primary-soft;
  }
  &__count {
    padding: 0 20rpx;
    box-sizing: border-box;
    font-size: 24rpx;
    font-weight: 600;
    color: #fff;
    background: $l-primary;
  }
  &__hint {
    padding: 28rpx 0;
    font-size: 24rpx;
    text-align: center;
    color: $l-text-3;
  }
  &__done {
    flex-shrink: 0;
    height: 88rpx;
    margin-top: 16rpx;
    border-radius: $l-radius-m;
    font-size: 30rpx;
    font-weight: 600;
    line-height: 88rpx;
    text-align: center;
    color: #fff;
    background: $l-primary;
    &:active {
      opacity: 0.85;
    }
  }
}
</style>
