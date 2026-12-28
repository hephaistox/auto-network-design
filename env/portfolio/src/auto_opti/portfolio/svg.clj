(ns auto-opti.portfolio.svg
  "The drawings of the portfolio: HTML and SVG written from vectors, `[:tag {attributes} & children]`, no library needed."
  (:require
   [clojure.string :as str]))

(defn- escape
  [s]
  (str/escape (str s)
              {\& "&amp;"
               \< "&lt;"
               \> "&gt;"
               \" "&quot;"}))

(defn html
  "The text of a `node`: a vector starting by a keyword is an element, another sequence its nodes one after the other, `nil` nothing."
  [node]
  (cond
    (and (vector? node) (keyword? (first node)))
    (let [[tag & children] node
          attributes (when (map? (first children)) (first children))
          tag (name tag)]
      (str "<"
           tag
           (str/join (for [[k v] attributes] (str " " (name k) "=\"" (escape v) "\"")))
           ">"
           (html (if attributes (rest children) children))
           (when-not (#{"meta" "link"} tag) (str "</" tag ">"))))
    (sequential? node) (str/join (map html node))
    (nil? node) ""
    :else (escape node)))

(defn number
  "`x` as a reader reads it, three decimals at most."
  [x]
  (cond
    (nil? x) "aucun"
    (not (number? x)) (str x)
    (= ##Inf (double x)) "+∞"
    (= ##-Inf (double x)) "−∞"
    :else (-> (String/format java.util.Locale/ROOT "%.3f" (object-array [(double x)]))
              (str/replace #"\.?0+$" "")
              (str/replace "." ",")
              (str/replace #"^-0$" "0")
              (str/replace "-" "−"))))

(defn- coordinate
  "A coordinate of a drawing. A value that is not a finite number has no place in it: the portfolio is not built."
  [x]
  (let [x (double x)]
    (when-not (Double/isFinite x) (throw (ex-info "Not a finite coordinate" {:value x})))
    (/ (Math/round (* 10 x)) 10.0)))

(def ^:private width 360)
(def ^:private height 220)
(def ^:private left 44)
(def ^:private right 340)
(def ^:private top 10)
(def ^:private bottom 192)

(defn- scale
  [[from to] start end]
  (let [ratio (/ (- end start) (double (- to from)))]
    (fn [v] (coordinate (+ start (* ratio (- v from)))))))

(defn- ticks
  "Round values, about four, within the range `from` to `to`."
  [[from to]]
  (let [raw (/ (- to from) 4.0)
        magnitude (Math/pow 10 (Math/floor (Math/log10 raw)))
        step (* magnitude
                (condp > (/ raw magnitude)
                  1.5 1
                  3.5 2
                  7.5 5
                  10))]
    (for [i (range (long (Math/ceil (- (/ from step) 1e-9)))
                   (inc (long (Math/floor (+ (/ to step) 1e-9)))))]
      (* i step))))

(defn chart
  "A drawing named `label`, over the ranges `x-range` and `y-range`. `marks` receives the functions placing a value on
  each axis and returns the nodes. `x-ticks` are `[value text]`, round values by default."
  [{:keys [label x-range y-range x-ticks]} marks]
  (let [x (scale x-range left right)
        y (scale y-range bottom top)]
    [:svg {:viewBox (str "0 0 " width " " height)
           :role "img"
           :aria-label label}
     (for [v (ticks y-range)]
       [:g
        [:line {:class "axis"
                :x1 left
                :x2 right
                :y1 (y v)
                :y2 (y v)}]
        [:text {:x (- left 6)
                :y (+ 4 (y v))
                :text-anchor "end"}
         (number v)]])
     (for [[v text] (or x-ticks (map (juxt identity number) (ticks x-range)))]
       [:text {:x (x v)
               :y (+ bottom 16)
               :text-anchor "middle"}
        text])
     (marks x y)]))

(defn bar
  "A bar from the axis up to `v`, between the abscissas `from` and `to`, with its `tooltip`."
  [x y from to v tooltip]
  (let [y0 (y 0)
        x0 (+ 1 (x from))]
    [:rect {:class "fill-1"
            :x x0
            :y (y v)
            :width (coordinate (max 1 (- (x to) 1 x0)))
            :height (coordinate (max 0 (- y0 (y v))))}
     [:title tooltip]]))

(defn line
  "A line of the class `class` through the `points`, `[abscissa ordinate]`."
  [x y class points]
  [:path {:class class
          :d (str "M" (str/join "L" (for [[a b] points] (str (x a) " " (y b)))))}])

(defn dots
  "A dot of the class `class` on each of the `points`, in a single element whatever their number."
  [x y class points]
  (when (seq points)
    [:path {:class (str class " dots")
            :d (str/join (for [[a b] points] (str "M" (x a) " " (y b) "h0")))}]))

(defn area
  "The band between the ordinates `low` and `high` of the `points`, `[abscissa low high]`."
  [x y points]
  [:path {:class "band"
          :d (str "M"
                  (str/join "L"
                            (concat (for [[a low _] points] (str (x a) " " (y low)))
                                    (for [[a _ high] (reverse points)] (str (x a) " " (y high)))))
                  "Z")}])

(defn legend
  "What each mark is: `[class text]`, the class of a filled mark or of a line."
  [& entries]
  [:p {:class "legend"}
   (for [[class text] entries]
     [:span
      [:svg {:viewBox "0 0 20 12"
             :aria-hidden "true"}
       (if (str/starts-with? class "line")
         [:path {:class class
                 :d (if (str/includes? class "dots") "M10 6h0" "M1 6h18")}]
         [:rect {:class class
                 :x 4
                 :y 0
                 :width 12
                 :height 12}])]
      " "
      text])])

(defn state
  "A state of a feature: its title, its drawing, `nil` when there is nothing to draw, its legend and its `facts`,
  `[name value]`."
  [title drawing legend & facts]
  [:figure
   [:h3 title]
   (or drawing
       [:p {:class "empty"}
        "Rien à dessiner : aucune valeur"])
   (when drawing legend)
   [:figcaption
    (str/join " ; " (for [[fact v] facts] (str fact " : " (if (string? v) v (number v)))))]])
