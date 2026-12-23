# 細管の半分割 0.64.5（21a2c815）
NarrowBE、NarrowItem、NarrowBlock、NarrowRenderer、NarrowFlowで2×2×2区画と内部接続を実装。直管長16÷2=8px、ポンプは2区画。各面4経路。Ponder、モデルと翻訳を更新。
旧形式は読み込み時に分割し、重なる旧配置は互換処理で維持。NarrowGameTestsとCreativeCatalogGameTests計18件合格。Gradle build成功。次回実ワールド移行とクライアント表示を確認。
