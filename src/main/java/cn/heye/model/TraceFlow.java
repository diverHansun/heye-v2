package cn.heye.model;

import java.util.List;

/** 用商品分类、名称推荐可选环节。图片仅用于展示，实际记录由农户逐条填写。 */
public record TraceFlow(String category, String label, List<String> keywords, List<String> stages) {
    // 先匹配具体品种，再匹配同分类的通用流程。发布页复用这份有序列表。
    public static final List<TraceFlow> ALL =
            List.of(
                    new TraceFlow(
                            "时令鲜果",
                            "草莓",
                            List.of("草莓"),
                            List.of("棚内定植", "花期授粉", "疏花疏果", "转色巡检", "清晨采摘", "果托分级", "预冷入库")),
                    new TraceFlow(
                            "时令鲜果",
                            "脐橙",
                            List.of("脐橙", "纽荷尔", "甜橙", "春橙"),
                            List.of(
                                    "果园修枝", "花量调查", "疏果定量", "果园巡查", "分区剪果", "糖度检测", "果径分级",
                                    "装箱贴码")),
                    new TraceFlow(
                            "粮油杂粮",
                            "水稻",
                            List.of("大米", "稻花香", "水稻", "粳米", "籼米"),
                            List.of(
                                    "浸种育秧", "水田插秧", "稻田巡护", "抽穗观察", "稻谷收割", "分仓烘干", "水分检测", "低温碾米",
                                    "真空包装")),
                    new TraceFlow(
                            "田园蔬菜",
                            "甜玉米",
                            List.of("玉米", "苞米"),
                            List.of("分垄播种", "查苗补缺", "抽雄吐丝", "乳熟度检查", "鲜穗采收", "选穗装箱", "冷藏待发")),
                    new TraceFlow(
                            "时令鲜果",
                            "蓝莓",
                            List.of("蓝莓"),
                            List.of("越冬修剪", "花期巡园", "铺设防鸟网", "果粉检查", "分批手采", "鲜果分装", "整盒预冷")),
                    new TraceFlow(
                            "山野风味",
                            "蜂蜜",
                            List.of("蜂蜜", "百花蜜", "椴树蜜", "槐花蜜", "荆条蜜", "枣花蜜", "土蜂蜜", "油菜蜜"),
                            List.of(
                                    "蜂场登记", "蜜源巡查", "封盖检查", "离心取蜜", "过滤静置", "含水量检测", "灌装留样",
                                    "封签入库")),
                    new TraceFlow(
                            "田园蔬菜",
                            "番茄",
                            List.of("番茄", "西红柿", "圣女果"),
                            List.of("穴盘育苗", "移栽定植", "搭架引蔓", "留穗疏果", "转色观察", "带蒂剪果", "隔层装箱")),
                    new TraceFlow(
                            "山野风味",
                            "绿茶",
                            List.of("绿茶", "龙井", "碧螺春", "毛峰", "毛尖"),
                            List.of("茶园巡护", "芽叶查验", "采青", "摊晾", "杀青", "揉捻", "烘干", "开汤审评", "密封罐装")),
                    new TraceFlow(
                            "粮油杂粮",
                            "小米",
                            List.of("小米", "谷子"),
                            List.of(
                                    "谷子条播", "间苗定苗", "谷穗巡查", "割谷脱粒", "摊晒翻谷", "筛选去石", "脱壳色选",
                                    "称重封袋")),
                    new TraceFlow(
                            "时令鲜果",
                            "鲜果",
                            List.of(),
                            List.of("果园管理", "花果管理", "成熟度检查", "采摘分选", "果品装箱")),
                    new TraceFlow(
                            "田园蔬菜",
                            "蔬菜",
                            List.of(),
                            List.of("播种育苗", "田间管理", "适期采收", "蔬菜分拣", "保鲜装箱")),
                    new TraceFlow(
                            "粮油杂粮",
                            "粮油杂粮",
                            List.of(),
                            List.of("整地播种", "苗情观察", "原粮收获", "清选干燥", "加工分装")),
                    new TraceFlow(
                            "山野风味",
                            "山野风味",
                            List.of(),
                            List.of("产地登记", "原料采集", "初加工", "抽样留存", "密封包装")));

    public static TraceFlow of(Product product) {
        return ALL.stream()
                .filter(flow -> flow.category.equals(product.getCategory()))
                .filter(
                        flow ->
                                flow.keywords.isEmpty()
                                        || flow.keywords.stream()
                                                .anyMatch(product.getName()::contains))
                .findFirst()
                .orElseThrow();
    }
}
