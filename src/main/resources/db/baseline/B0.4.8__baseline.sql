-- B0.4.8: 本番のスキーマ定義（表・列・インデックス・制約・文字コード）と、マスタの初期データ。
-- マスタ（industry・bs_subject・pl_subject・scraping_keyword）は本番の行、view_filter_setting は V 由来の既定値。
-- 空のスキーマにだけ適用される baseline migration。MariaDB 専用。生成手順は CONTRIBUTING.md を参照。
SET FOREIGN_KEY_CHECKS = 0;
CREATE TABLE `analysis_result` (
  `id` bigint(20) unsigned NOT NULL AUTO_INCREMENT,
  `company_code` char(5) NOT NULL COMMENT '企業コード',
  `document_period` date NOT NULL COMMENT '期間',
  `corporate_value` float NOT NULL COMMENT '企業価値',
  `rim_value` float DEFAULT NULL COMMENT 'RIM理論株価',
  `document_type_code` char(3) NOT NULL COMMENT '書類種別コード',
  `submit_date` date NOT NULL COMMENT '提出日',
  `document_id` char(8) NOT NULL COMMENT '書類ID',
  `created_at` datetime NOT NULL DEFAULT curtime() COMMENT '登録日',
  `quarter_type` char(1) DEFAULT NULL COMMENT '四半期種別' CHECK (`quarter_type` in ('1','2','3','4','H')),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_ar` (`company_code`,`document_period`,`document_type_code`,`submit_date`),
  KEY `fk_ar_document_id` (`document_id`),
  CONSTRAINT `fk_ar_document_id` FOREIGN KEY (`document_id`) REFERENCES `document` (`document_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb3;
CREATE TABLE `bs_subject` (
  `id` int(11) NOT NULL AUTO_INCREMENT,
  `outline_subject_id` varchar(10) DEFAULT NULL COMMENT '大科目ID',
  `detail_subject_id` varchar(10) DEFAULT NULL COMMENT '小科目ID',
  `name` varchar(100) NOT NULL COMMENT '科目名',
  PRIMARY KEY (`id`),
  UNIQUE KEY `outline_subject_id` (`outline_subject_id`,`detail_subject_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb3;
CREATE TABLE `company` (
  `code` char(5) DEFAULT NULL COMMENT '企業コード',
  `company_name` varchar(100) NOT NULL COMMENT '企業名',
  `industry_id` int(10) NOT NULL COMMENT '業種ID',
  `edinet_code` char(6) NOT NULL COMMENT 'EDINETコード',
  `list_categories` char(1) DEFAULT NULL COMMENT '上場区分' CHECK (`list_categories` in ('0','1','9')),
  `consolidated` char(1) DEFAULT NULL COMMENT '連結の有無' CHECK (`consolidated` in ('0','1','9')),
  `capital_stock` int(11) DEFAULT NULL COMMENT '資本金',
  `settlement_date` varchar(6) DEFAULT NULL COMMENT '提出日',
  `favorite` char(1) NOT NULL DEFAULT '0' COMMENT 'お気に入り' CHECK (`favorite` in ('0','1')),
  `removed` char(1) NOT NULL DEFAULT '0' COMMENT '除外フラグ' CHECK (`removed` in ('0','1')),
  `star` char(1) NOT NULL DEFAULT '0' COMMENT '注目' CHECK (`star` in ('0','1')),
  `created_at` datetime NOT NULL COMMENT '登録日',
  `updated_at` datetime NOT NULL COMMENT '更新日',
  PRIMARY KEY (`edinet_code`),
  UNIQUE KEY `code` (`code`),
  KEY `industry_id` (`industry_id`),
  CONSTRAINT `company_ibfk_1` FOREIGN KEY (`industry_id`) REFERENCES `industry` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb3;
CREATE TABLE `corporate_view` (
  `code` char(4) NOT NULL COMMENT '企業コード',
  `name` varchar(100) NOT NULL COMMENT '企業名',
  `submit_date` date DEFAULT NULL COMMENT '提出日',
  `latest_document_type_code` char(3) NOT NULL,
  `latest_corporate_value` float DEFAULT NULL COMMENT '最新企業価値',
  `three_average_corporate_value` float DEFAULT NULL COMMENT '3年平均企業価値',
  `three_standard_deviation` float DEFAULT NULL COMMENT '3年標準偏差',
  `three_coefficient_of_variation` float DEFAULT NULL COMMENT '3年変動係数',
  `five_average_corporate_value` float DEFAULT NULL COMMENT '5年平均企業価値',
  `five_standard_deviation` float DEFAULT NULL COMMENT '5年標準偏差',
  `five_coefficient_of_variation` float DEFAULT NULL COMMENT '5年変動係数',
  `ten_average_corporate_value` float DEFAULT NULL COMMENT '10年平均企業価値',
  `ten_standard_deviation` float DEFAULT NULL COMMENT '10年標準偏差',
  `ten_coefficient_of_variation` float DEFAULT NULL COMMENT '10年変動係数',
  `all_average_corporate_value` float DEFAULT NULL COMMENT '全平均企業価値',
  `all_standard_deviation` float DEFAULT NULL COMMENT '全標準偏差',
  `all_coefficient_of_variation` float DEFAULT NULL COMMENT '全変動係数',
  `average_stock_price` float DEFAULT NULL COMMENT '提出日株価平均',
  `import_date` date DEFAULT NULL COMMENT '株価取得日',
  `latest_stock_price` float DEFAULT NULL COMMENT '最新株価',
  `three_discount_value` float DEFAULT NULL COMMENT '3年割安値',
  `three_discount_rate` float DEFAULT NULL COMMENT '3年割安度',
  `five_discount_value` float DEFAULT NULL COMMENT '5年割安値',
  `five_discount_rate` float DEFAULT NULL COMMENT '5年割安度',
  `ten_discount_value` float DEFAULT NULL COMMENT '10年割安値',
  `ten_discount_rate` float DEFAULT NULL COMMENT '10年割安度',
  `all_discount_value` float DEFAULT NULL COMMENT '全割安値',
  `all_discount_rate` float DEFAULT NULL COMMENT '全割安度',
  `count_year` int(11) DEFAULT NULL COMMENT '対象年カウント',
  `forecast_stock` float DEFAULT NULL COMMENT '株価予想',
  `price_corporate_value_ratio` float DEFAULT NULL COMMENT '株価企業価値率',
  `per` float DEFAULT NULL COMMENT '株価収益率',
  `pbr` float DEFAULT NULL COMMENT '株価純資産倍率',
  `graham_index` float DEFAULT NULL COMMENT 'グレアム指数',
  `bps` float DEFAULT NULL COMMENT '1株当たり純資産',
  `eps` float DEFAULT NULL COMMENT '1株当たり当期純利益',
  `roe` float DEFAULT NULL COMMENT '自己資本利益率',
  `roa` float DEFAULT NULL COMMENT '総資産利益率',
  `created_at` datetime NOT NULL DEFAULT curtime() COMMENT '登録日',
  `updated_at` datetime NOT NULL DEFAULT curtime() COMMENT '更新日',
  PRIMARY KEY (`code`,`latest_document_type_code`),
  UNIQUE KEY `uk_cv` (`code`,`latest_document_type_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb3;
CREATE TABLE `document` (
  `id` int(11) NOT NULL AUTO_INCREMENT,
  `document_id` char(8) NOT NULL COMMENT '書類ID',
  `document_type_code` char(3) DEFAULT NULL COMMENT '書類種別コード',
  `edinet_code` char(6) DEFAULT NULL COMMENT 'EDINETコード',
  `document_period` date DEFAULT NULL COMMENT '対象期間',
  `submit_date` date NOT NULL COMMENT '提出日',
  `downloaded` char(1) NOT NULL DEFAULT '0' COMMENT 'ダウンロードステータス' CHECK (`downloaded` in ('0','1','5','9')),
  `decoded` char(1) NOT NULL DEFAULT '0' COMMENT 'ファイル解凍ステータス' CHECK (`decoded` in ('0','1','5','9')),
  `scraped_number_of_shares` char(1) NOT NULL DEFAULT '0' COMMENT 'スクレイピング（株式総数）ステータス' CHECK (`scraped_number_of_shares` in ('0','1','5','9')),
  `number_of_shares_document_path` varchar(256) DEFAULT NULL COMMENT 'ドキュメントファイル（株式総数）パス',
  `scraped_bs` char(1) NOT NULL DEFAULT '0' COMMENT 'スクレイピング（貸借対照表）ステータス' CHECK (`scraped_bs` in ('0','1','5','9')),
  `bs_document_path` varchar(256) DEFAULT NULL COMMENT 'ドキュメントファイル（貸借対照表）パス',
  `scraped_pl` char(1) NOT NULL DEFAULT '0' COMMENT 'スクレイピング（損益計算書）ステータス' CHECK (`scraped_pl` in ('0','1','5','9')),
  `pl_document_path` varchar(256) DEFAULT NULL COMMENT 'ドキュメントファイル（損益計算書）パス',
  `scraped_cf` char(1) NOT NULL DEFAULT '0' COMMENT 'スクレイピング（キャッシュ・フロー計算書）ステータス' CHECK (`scraped_cf` in ('0','1','5','9')),
  `cf_document_path` varchar(256) DEFAULT NULL COMMENT 'ドキュメントファイル（キャッシュ・フロー計算書）パス',
  `removed` char(1) NOT NULL DEFAULT '0' COMMENT '除外フラグ' CHECK (`removed` in ('0','1')),
  `created_at` datetime NOT NULL COMMENT '登録日',
  `updated_at` datetime NOT NULL COMMENT '更新日',
  PRIMARY KEY (`id`),
  UNIQUE KEY `document_id` (`document_id`),
  KEY `edinet_code` (`edinet_code`),
  KEY `index_document_type_code` (`document_type_code`),
  KEY `index_submit_date` (`submit_date`),
  CONSTRAINT `document_ibfk_1` FOREIGN KEY (`edinet_code`) REFERENCES `company` (`edinet_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb3;
CREATE TABLE `edinet_document` (
  `id` int(11) NOT NULL AUTO_INCREMENT,
  `doc_id` char(8) NOT NULL COMMENT '書類ID',
  `edinet_code` char(6) DEFAULT NULL COMMENT '提出者EDINETコード',
  `sec_code` char(5) DEFAULT NULL COMMENT '提出者証券コード',
  `jcn` char(13) DEFAULT NULL COMMENT '提出者法人番号',
  `filer_name` varchar(128) DEFAULT NULL COMMENT '提出者名',
  `fund_code` char(6) DEFAULT NULL COMMENT 'ファンドコード',
  `ordinance_code` char(3) DEFAULT NULL COMMENT '府令コード',
  `form_code` char(6) DEFAULT NULL COMMENT '様式コード',
  `doc_type_code` char(3) DEFAULT NULL COMMENT '書類種別コード',
  `period_start` char(10) DEFAULT NULL COMMENT '期間（自）',
  `period_end` char(10) DEFAULT NULL COMMENT '期間（至）',
  `submit_date_time` char(16) DEFAULT NULL COMMENT '提出日時',
  `doc_description` varchar(147) DEFAULT NULL COMMENT '提出書類概要',
  `issuer_edinet_code` char(6) DEFAULT NULL COMMENT '発行会社EDINETコード',
  `subject_edinet_code` char(6) DEFAULT NULL COMMENT '対象EDINETコード',
  `subsidiary_edinet_code` varchar(69) DEFAULT NULL COMMENT '小会社EDINETコード',
  `current_report_reason` varchar(1000) DEFAULT NULL COMMENT '臨報提出事由',
  `parent_doc_id` char(8) DEFAULT NULL COMMENT '親書類管理番号',
  `ope_date_time` char(16) DEFAULT NULL COMMENT '操作日時',
  `withdrawal_status` char(1) DEFAULT NULL COMMENT '取下区分',
  `doc_info_edit_status` char(1) DEFAULT NULL COMMENT '書類情報修正区分',
  `disclosure_status` char(1) DEFAULT NULL COMMENT '開示不開示区分',
  `xbrl_flag` char(1) DEFAULT NULL COMMENT 'XBRL有無フラグ',
  `pdf_flag` char(1) DEFAULT NULL COMMENT 'PDF有無フラグ',
  `attach_doc_flag` char(1) DEFAULT NULL COMMENT '代替書面・添付文書有無フラグ',
  `english_doc_flag` char(1) DEFAULT NULL COMMENT '英文ファイル有無フラグ',
  `created_at` datetime NOT NULL COMMENT '登録日',
  PRIMARY KEY (`id`),
  UNIQUE KEY `doc_id` (`doc_id`),
  KEY `index_submit_date_time` (`submit_date_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb3;
CREATE TABLE `edinet_list_view` (
  `submit_date` date NOT NULL COMMENT '提出日',
  `count_all` int(11) NOT NULL COMMENT '総件数',
  `count_target` int(11) NOT NULL COMMENT '処理対象件数',
  `count_scraped` int(11) NOT NULL COMMENT '処理済件数',
  `count_analyzed` int(11) NOT NULL COMMENT '分析済件数',
  `cant_scraped_id` varchar(1000) DEFAULT NULL COMMENT '未分析コード',
  `not_analyzed_id` varchar(1000) DEFAULT NULL COMMENT '処理確認コード',
  `count_not_scraped` int(11) NOT NULL COMMENT '未処理件数',
  `count_not_target` int(11) NOT NULL COMMENT '対象外件数',
  `created_at` datetime NOT NULL COMMENT '登録日',
  `updated_at` datetime NOT NULL COMMENT '更新日',
  PRIMARY KEY (`submit_date`),
  UNIQUE KEY `submit_date` (`submit_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb3;
CREATE TABLE `financial_statement` (
  `id` bigint(20) unsigned NOT NULL AUTO_INCREMENT,
  `company_code` char(5) DEFAULT NULL COMMENT '企業コード',
  `edinet_code` char(6) NOT NULL COMMENT 'EDINETコード',
  `financial_statement_id` varchar(10) NOT NULL COMMENT '財務諸表ID',
  `subject_id` varchar(10) NOT NULL COMMENT '科目ID',
  `period_start` date NOT NULL COMMENT '開始日',
  `period_end` date NOT NULL COMMENT '終了日',
  `value` bigint(20) DEFAULT NULL COMMENT '値',
  `document_type_code` char(3) NOT NULL COMMENT '書類種別コード',
  `submit_date` date NOT NULL COMMENT '提出日',
  `document_id` char(8) NOT NULL COMMENT '書類ID',
  `created_type` char(1) NOT NULL COMMENT '登録方法',
  `created_at` datetime NOT NULL DEFAULT curtime() COMMENT '登録日',
  `quarter_type` char(1) DEFAULT NULL COMMENT '四半期種別' CHECK (`quarter_type` in ('1','2','3','4','H')),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_fs` (`edinet_code`,`financial_statement_id`,`subject_id`,`period_end`,`document_type_code`,`submit_date`),
  KEY `fk_fs_document_id` (`document_id`),
  CONSTRAINT `fk_fs_document_id` FOREIGN KEY (`document_id`) REFERENCES `document` (`document_id`),
  CONSTRAINT `fk_fs_edinet_code` FOREIGN KEY (`edinet_code`) REFERENCES `company` (`edinet_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb3;
CREATE TABLE `industry` (
  `id` int(11) NOT NULL AUTO_INCREMENT,
  `name` varchar(100) NOT NULL COMMENT '業種名',
  `created_at` datetime NOT NULL COMMENT '登録日',
  `operating_profit_weight` decimal(10,4) NOT NULL DEFAULT 10.0000 COMMENT '営業利益倍率(業種別)',
  `current_liabilities_ratio` decimal(10,4) NOT NULL DEFAULT 1.2000 COMMENT '流動負債調整係数(業種別)',
  `cost_of_equity` decimal(6,4) NOT NULL DEFAULT 0.0800 COMMENT '資本コスト(業種別・RIM用)',
  PRIMARY KEY (`id`),
  UNIQUE KEY `name` (`name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb3;
CREATE TABLE `investment_indicator` (
  `id` bigint(20) unsigned NOT NULL AUTO_INCREMENT,
  `stock_id` bigint(20) unsigned NOT NULL COMMENT '株価ID',
  `analysis_result_id` bigint(20) unsigned NOT NULL COMMENT '企業価値ID',
  `company_code` char(5) NOT NULL COMMENT '企業コード',
  `target_date` date NOT NULL COMMENT '対象日付',
  `price_corporate_value_ratio` float NOT NULL COMMENT '株価企業価値率',
  `per` float DEFAULT NULL COMMENT '株価収益率',
  `pbr` float DEFAULT NULL COMMENT '株価純資産倍率',
  `graham_index` float DEFAULT NULL COMMENT 'グレアム指数',
  `document_id` char(8) NOT NULL COMMENT '書類ID',
  `created_at` datetime NOT NULL DEFAULT curtime() COMMENT '登録日',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_ii` (`company_code`,`target_date`),
  KEY `fk_ii_stock_id` (`stock_id`),
  KEY `fk_ii_analysis_result_id` (`analysis_result_id`),
  KEY `fk_ii_document_id` (`document_id`),
  CONSTRAINT `fk_ii_analysis_result_id` FOREIGN KEY (`analysis_result_id`) REFERENCES `analysis_result` (`id`),
  CONSTRAINT `fk_ii_document_id` FOREIGN KEY (`document_id`) REFERENCES `document` (`document_id`),
  CONSTRAINT `fk_ii_stock_id` FOREIGN KEY (`stock_id`) REFERENCES `stock_price` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb3;
CREATE TABLE `minkabu` (
  `id` int(11) NOT NULL AUTO_INCREMENT,
  `company_code` char(5) NOT NULL COMMENT '企業コード',
  `target_date` date NOT NULL COMMENT '対象日付',
  `stock_price` float DEFAULT NULL COMMENT '現在株価',
  `goals_stock` float DEFAULT NULL COMMENT '予想株価',
  `theoretical_stock` float DEFAULT NULL COMMENT '理論株価',
  `individual_investors_stock` float DEFAULT NULL COMMENT '個人投資家の予想株価',
  `securities_analyst_stock` float DEFAULT NULL COMMENT '証券アナリストの予想株価',
  `created_at` datetime NOT NULL COMMENT '登録日',
  PRIMARY KEY (`id`),
  UNIQUE KEY `company_code` (`company_code`,`target_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb3;
CREATE TABLE `pl_subject` (
  `id` int(11) NOT NULL AUTO_INCREMENT,
  `outline_subject_id` varchar(10) DEFAULT NULL COMMENT '大科目ID',
  `detail_subject_id` varchar(10) DEFAULT NULL COMMENT '小科目ID',
  `priority` int(2) DEFAULT NULL COMMENT '優先度',
  `name` varchar(100) NOT NULL COMMENT '科目名',
  PRIMARY KEY (`id`),
  UNIQUE KEY `outline_subject_id` (`outline_subject_id`,`detail_subject_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb3;
CREATE TABLE `scraping_keyword` (
  `id` int(11) NOT NULL AUTO_INCREMENT,
  `financial_statement_id` varchar(10) NOT NULL COMMENT '財務諸表ID',
  `keyword` varchar(256) NOT NULL COMMENT 'キーワード',
  `priority` int(2) DEFAULT NULL COMMENT '優先度',
  `remarks` varchar(100) DEFAULT NULL COMMENT '備考',
  `created_at` datetime NOT NULL DEFAULT current_timestamp() COMMENT '登録日',
  PRIMARY KEY (`id`),
  UNIQUE KEY `keyword` (`keyword`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb3;
CREATE TABLE `stock_price` (
  `id` bigint(20) unsigned NOT NULL AUTO_INCREMENT,
  `company_code` char(5) NOT NULL COMMENT '企業コード',
  `target_date` date NOT NULL COMMENT '対象日付',
  `stock_price` float NOT NULL COMMENT '終値',
  `opening_price` float DEFAULT NULL COMMENT '始値',
  `high_price` float DEFAULT NULL COMMENT '高値',
  `low_price` float DEFAULT NULL COMMENT '安値',
  `volume` int(11) DEFAULT NULL COMMENT '出来高',
  `per` varchar(10) DEFAULT NULL COMMENT '予想PER',
  `pbr` varchar(10) DEFAULT NULL COMMENT '実績PBR',
  `roe` varchar(10) DEFAULT NULL COMMENT '予想ROE',
  `number_of_shares` varchar(50) DEFAULT NULL COMMENT '普通株式数',
  `market_capitalization` varchar(50) DEFAULT NULL COMMENT '時価総額',
  `dividend_yield` varchar(10) DEFAULT NULL COMMENT '予想配当利回り',
  `shareholder_benefit` varchar(100) DEFAULT NULL COMMENT '株式優待',
  `source_of` char(1) NOT NULL COMMENT '取得元',
  `created_at` datetime NOT NULL COMMENT '登録日',
  `updated_at` datetime NOT NULL DEFAULT curtime() COMMENT '更新日',
  PRIMARY KEY (`id`),
  UNIQUE KEY `company_code_target_date_source_of` (`company_code`,`target_date`,`source_of`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb3;
CREATE TABLE `system_event` (
  `id` bigint(20) unsigned NOT NULL AUTO_INCREMENT,
  `event_type` varchar(10) NOT NULL COMMENT 'イベント種別' CHECK (`event_type` in ('ERROR','WARNING')),
  `source` varchar(100) NOT NULL COMMENT '発生元',
  `message` varchar(1000) NOT NULL COMMENT 'メッセージ',
  `occurred_at` datetime NOT NULL DEFAULT curtime() COMMENT '発生日時',
  PRIMARY KEY (`id`),
  KEY `idx_system_event_occurred_at` (`occurred_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb3;
CREATE TABLE `valuation` (
  `id` bigint(20) unsigned NOT NULL AUTO_INCREMENT,
  `company_code` char(5) NOT NULL COMMENT '企業コード',
  `submit_date` date NOT NULL COMMENT '提出日',
  `target_date` date NOT NULL COMMENT '対象日付',
  `stock_price_id` bigint(20) unsigned DEFAULT NULL COMMENT '株価ID',
  `stock_price` float NOT NULL COMMENT '株価終値',
  `investment_indicator_id` bigint(20) unsigned DEFAULT NULL COMMENT '投資指標ID',
  `graham_index` float DEFAULT NULL COMMENT 'グレアム指数',
  `day_since_submit_date` int(11) NOT NULL COMMENT '提出日からの月数',
  `difference_from_submit_date` float NOT NULL COMMENT '提出日との株価の差',
  `submit_date_ratio` float NOT NULL COMMENT '提出日との株価比率',
  `discount_value` float NOT NULL COMMENT '割安値',
  `discount_rate` float NOT NULL COMMENT '割安度',
  `analysis_result_id` bigint(20) unsigned NOT NULL COMMENT '企業価値ID',
  `created_at` datetime NOT NULL DEFAULT curtime() COMMENT '登録日',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_v` (`company_code`,`submit_date`,`target_date`),
  KEY `fk_v_stock_price` (`stock_price_id`),
  KEY `fk_v_investment_indicator` (`investment_indicator_id`),
  KEY `fk_v_analysis_result` (`analysis_result_id`),
  CONSTRAINT `fk_v_analysis_result` FOREIGN KEY (`analysis_result_id`) REFERENCES `analysis_result` (`id`),
  CONSTRAINT `fk_v_investment_indicator` FOREIGN KEY (`investment_indicator_id`) REFERENCES `investment_indicator` (`id`) ON DELETE SET NULL,
  CONSTRAINT `fk_v_stock_price` FOREIGN KEY (`stock_price_id`) REFERENCES `stock_price` (`id`) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb3;
CREATE TABLE `valuation_view` (
  `code` char(4) NOT NULL COMMENT '企業コード',
  `name` varchar(100) NOT NULL COMMENT '企業名',
  `target_date` date NOT NULL COMMENT '対象日付',
  `stock_price` float NOT NULL COMMENT '株価終値',
  `graham_index` float DEFAULT NULL COMMENT 'グレアム指数',
  `discount_value` float NOT NULL COMMENT '割安値',
  `discount_rate` float NOT NULL COMMENT '割安度',
  `submit_date` date NOT NULL COMMENT '提出日',
  `stock_price_of_submit_date` float NOT NULL COMMENT '提出日の株価終値',
  `day_since_submit_date` int(11) NOT NULL COMMENT '提出日からの日数',
  `difference_from_submit_date` float NOT NULL COMMENT '提出日との株価の差',
  `submit_date_ratio` float NOT NULL COMMENT '提出日との株価比率',
  `graham_index_of_submit_date` float DEFAULT NULL COMMENT '提出日のグレアム指数',
  `corporate_value` float NOT NULL COMMENT '企業価値',
  `dividend_yield` float DEFAULT NULL COMMENT '予想配当利回り',
  `created_at` datetime NOT NULL DEFAULT curtime() COMMENT '登録日',
  `updated_at` datetime NOT NULL DEFAULT curtime() COMMENT '更新日',
  PRIMARY KEY (`code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb3;
CREATE TABLE `view_filter_setting` (
  `id` int(10) NOT NULL COMMENT 'ID',
  `discount_rate` decimal(10,2) NOT NULL COMMENT '割安度',
  `outlier_of_standard_deviation` decimal(10,2) NOT NULL COMMENT '標準偏差の外れ値',
  `coefficient_of_variation` decimal(10,3) NOT NULL COMMENT '変動係数',
  `diff_forecast_stock` decimal(10,2) NOT NULL COMMENT '予想株価差',
  `corporate_size` int(10) NOT NULL COMMENT '提出日の表示範囲日数',
  `updated_at` datetime NOT NULL DEFAULT curtime() COMMENT '更新日',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb3;
INSERT INTO `industry` (`id`, `name`, `created_at`, `operating_profit_weight`, `current_liabilities_ratio`, `cost_of_equity`) VALUES (1,'水産・農林業','2020-07-12 00:09:42',8.2600,1.2000,0.0800);
INSERT INTO `industry` (`id`, `name`, `created_at`, `operating_profit_weight`, `current_liabilities_ratio`, `cost_of_equity`) VALUES (2,'建設業','2020-07-12 00:09:42',12.0000,1.2000,0.0800);
INSERT INTO `industry` (`id`, `name`, `created_at`, `operating_profit_weight`, `current_liabilities_ratio`, `cost_of_equity`) VALUES (3,'卸売業','2020-07-12 00:09:42',9.9200,1.2000,0.0800);
INSERT INTO `industry` (`id`, `name`, `created_at`, `operating_profit_weight`, `current_liabilities_ratio`, `cost_of_equity`) VALUES (4,'非鉄金属','2020-07-12 00:09:42',25.7400,1.2000,0.0800);
INSERT INTO `industry` (`id`, `name`, `created_at`, `operating_profit_weight`, `current_liabilities_ratio`, `cost_of_equity`) VALUES (5,'石油・石炭製品','2020-07-12 00:09:42',9.5100,1.2000,0.0800);
INSERT INTO `industry` (`id`, `name`, `created_at`, `operating_profit_weight`, `current_liabilities_ratio`, `cost_of_equity`) VALUES (6,'内国法人・組合（有価証券報告書等の提出義務者以外）','2020-07-12 00:09:42',10.0000,1.2000,0.0800);
INSERT INTO `industry` (`id`, `name`, `created_at`, `operating_profit_weight`, `current_liabilities_ratio`, `cost_of_equity`) VALUES (7,'サービス業','2020-07-12 00:09:42',13.4600,1.2000,0.0800);
INSERT INTO `industry` (`id`, `name`, `created_at`, `operating_profit_weight`, `current_liabilities_ratio`, `cost_of_equity`) VALUES (8,'機械','2020-07-12 00:09:42',17.4800,1.2000,0.0800);
INSERT INTO `industry` (`id`, `name`, `created_at`, `operating_profit_weight`, `current_liabilities_ratio`, `cost_of_equity`) VALUES (9,'鉱業','2020-07-12 00:09:42',7.9800,1.2000,0.0800);
INSERT INTO `industry` (`id`, `name`, `created_at`, `operating_profit_weight`, `current_liabilities_ratio`, `cost_of_equity`) VALUES (10,'金属製品','2020-07-12 00:09:42',10.6200,1.2000,0.0800);
INSERT INTO `industry` (`id`, `name`, `created_at`, `operating_profit_weight`, `current_liabilities_ratio`, `cost_of_equity`) VALUES (11,'不動産業','2020-07-12 00:09:42',8.8100,1.2000,0.0800);
INSERT INTO `industry` (`id`, `name`, `created_at`, `operating_profit_weight`, `current_liabilities_ratio`, `cost_of_equity`) VALUES (12,'情報・通信業','2020-07-12 00:09:42',14.2200,1.2000,0.0800);
INSERT INTO `industry` (`id`, `name`, `created_at`, `operating_profit_weight`, `current_liabilities_ratio`, `cost_of_equity`) VALUES (13,'食料品','2020-07-12 00:09:42',15.2600,1.2000,0.0800);
INSERT INTO `industry` (`id`, `name`, `created_at`, `operating_profit_weight`, `current_liabilities_ratio`, `cost_of_equity`) VALUES (14,'小売業','2020-07-12 00:09:42',15.6100,1.2000,0.0800);
INSERT INTO `industry` (`id`, `name`, `created_at`, `operating_profit_weight`, `current_liabilities_ratio`, `cost_of_equity`) VALUES (15,'化学','2020-07-12 00:09:42',15.7500,1.2000,0.0800);
INSERT INTO `industry` (`id`, `name`, `created_at`, `operating_profit_weight`, `current_liabilities_ratio`, `cost_of_equity`) VALUES (16,'繊維製品','2020-07-12 00:09:42',11.7300,1.2000,0.0800);
INSERT INTO `industry` (`id`, `name`, `created_at`, `operating_profit_weight`, `current_liabilities_ratio`, `cost_of_equity`) VALUES (17,'輸送用機器','2020-07-12 00:09:42',13.8100,1.2000,0.0800);
INSERT INTO `industry` (`id`, `name`, `created_at`, `operating_profit_weight`, `current_liabilities_ratio`, `cost_of_equity`) VALUES (18,'証券、商品先物取引業','2020-07-12 00:09:42',9.7800,1.2000,0.0800);
INSERT INTO `industry` (`id`, `name`, `created_at`, `operating_profit_weight`, `current_liabilities_ratio`, `cost_of_equity`) VALUES (19,'ガラス・土石製品','2020-07-12 00:09:42',21.8500,1.2000,0.0800);
INSERT INTO `industry` (`id`, `name`, `created_at`, `operating_profit_weight`, `current_liabilities_ratio`, `cost_of_equity`) VALUES (20,'電気機器','2020-07-12 00:09:42',24.0100,1.2000,0.0800);
INSERT INTO `industry` (`id`, `name`, `created_at`, `operating_profit_weight`, `current_liabilities_ratio`, `cost_of_equity`) VALUES (21,'その他製品','2020-07-12 00:09:42',14.4300,1.2000,0.0800);
INSERT INTO `industry` (`id`, `name`, `created_at`, `operating_profit_weight`, `current_liabilities_ratio`, `cost_of_equity`) VALUES (22,'パルプ・紙','2020-07-12 00:09:42',11.0300,1.2000,0.0800);
INSERT INTO `industry` (`id`, `name`, `created_at`, `operating_profit_weight`, `current_liabilities_ratio`, `cost_of_equity`) VALUES (23,'その他金融業','2020-07-12 00:09:42',8.9500,1.2000,0.0800);
INSERT INTO `industry` (`id`, `name`, `created_at`, `operating_profit_weight`, `current_liabilities_ratio`, `cost_of_equity`) VALUES (24,'医薬品','2020-07-12 00:09:42',14.3600,1.2000,0.0800);
INSERT INTO `industry` (`id`, `name`, `created_at`, `operating_profit_weight`, `current_liabilities_ratio`, `cost_of_equity`) VALUES (25,'ゴム製品','2020-07-12 00:09:42',8.9500,1.2000,0.0800);
INSERT INTO `industry` (`id`, `name`, `created_at`, `operating_profit_weight`, `current_liabilities_ratio`, `cost_of_equity`) VALUES (26,'精密機器','2020-07-12 00:09:42',19.4300,1.2000,0.0800);
INSERT INTO `industry` (`id`, `name`, `created_at`, `operating_profit_weight`, `current_liabilities_ratio`, `cost_of_equity`) VALUES (27,'鉄鋼','2020-07-12 00:09:43',7.9100,1.2000,0.0800);
INSERT INTO `industry` (`id`, `name`, `created_at`, `operating_profit_weight`, `current_liabilities_ratio`, `cost_of_equity`) VALUES (28,'銀行業','2020-07-12 00:09:43',12.8400,1.2000,0.0800);
INSERT INTO `industry` (`id`, `name`, `created_at`, `operating_profit_weight`, `current_liabilities_ratio`, `cost_of_equity`) VALUES (29,'保険業','2020-07-12 00:09:43',10.7500,1.2000,0.0800);
INSERT INTO `industry` (`id`, `name`, `created_at`, `operating_profit_weight`, `current_liabilities_ratio`, `cost_of_equity`) VALUES (30,'陸運業','2020-07-12 00:09:43',9.6400,1.2000,0.0800);
INSERT INTO `industry` (`id`, `name`, `created_at`, `operating_profit_weight`, `current_liabilities_ratio`, `cost_of_equity`) VALUES (31,'倉庫・運輸関連','2020-07-12 00:09:43',13.0400,1.2000,0.0800);
INSERT INTO `industry` (`id`, `name`, `created_at`, `operating_profit_weight`, `current_liabilities_ratio`, `cost_of_equity`) VALUES (32,'海運業','2020-07-12 00:09:43',4.1600,1.2000,0.0800);
INSERT INTO `industry` (`id`, `name`, `created_at`, `operating_profit_weight`, `current_liabilities_ratio`, `cost_of_equity`) VALUES (33,'空運業','2020-07-12 00:09:43',7.0800,1.2000,0.0800);
INSERT INTO `industry` (`id`, `name`, `created_at`, `operating_profit_weight`, `current_liabilities_ratio`, `cost_of_equity`) VALUES (34,'電気・ガス業','2020-07-12 00:09:43',6.4500,1.2000,0.0800);
INSERT INTO `industry` (`id`, `name`, `created_at`, `operating_profit_weight`, `current_liabilities_ratio`, `cost_of_equity`) VALUES (35,'外国法人・組合','2020-07-12 00:09:43',10.0000,1.2000,0.0800);
INSERT INTO `industry` (`id`, `name`, `created_at`, `operating_profit_weight`, `current_liabilities_ratio`, `cost_of_equity`) VALUES (36,'外国法人・組合（有価証券報告書等の提出義務者以外）','2020-07-12 00:09:43',10.0000,1.2000,0.0800);
INSERT INTO `industry` (`id`, `name`, `created_at`, `operating_profit_weight`, `current_liabilities_ratio`, `cost_of_equity`) VALUES (37,'外国政府等','2020-07-12 00:09:43',10.0000,1.2000,0.0800);
INSERT INTO `industry` (`id`, `name`, `created_at`, `operating_profit_weight`, `current_liabilities_ratio`, `cost_of_equity`) VALUES (38,'個人（組合発行者を除く）','2020-07-12 00:09:43',10.0000,1.2000,0.0800);
INSERT INTO `industry` (`id`, `name`, `created_at`, `operating_profit_weight`, `current_liabilities_ratio`, `cost_of_equity`) VALUES (39,'個人（非居住者）（組合発行者を除く）','2020-07-12 00:09:43',10.0000,1.2000,0.0800);
INSERT INTO `industry` (`id`, `name`, `created_at`, `operating_profit_weight`, `current_liabilities_ratio`, `cost_of_equity`) VALUES (40,'その他（仮登録用）','2020-09-13 11:20:53',10.0000,1.2000,0.0800);
INSERT INTO `bs_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `name`) VALUES (1,'1','3','流動資産');
INSERT INTO `bs_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `name`) VALUES (2,'1','1','流動資産合計');
INSERT INTO `bs_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `name`) VALUES (3,'2',NULL,'有形固定資産');
INSERT INTO `bs_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `name`) VALUES (4,'3',NULL,'無形固定資産');
INSERT INTO `bs_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `name`) VALUES (5,'4','2','投資その他の資産');
INSERT INTO `bs_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `name`) VALUES (6,'4','1','投資その他の資産合計');
INSERT INTO `bs_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `name`) VALUES (7,'5','1','固定資産合計');
INSERT INTO `bs_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `name`) VALUES (8,'6',NULL,'繰延資産');
INSERT INTO `bs_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `name`) VALUES (9,'7',NULL,'資産合計');
INSERT INTO `bs_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `name`) VALUES (10,'8','3','流動負債');
INSERT INTO `bs_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `name`) VALUES (11,'8','1','流動負債合計');
INSERT INTO `bs_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `name`) VALUES (12,'9','3','固定負債');
INSERT INTO `bs_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `name`) VALUES (13,'9','1','固定負債合計');
INSERT INTO `bs_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `name`) VALUES (14,'10',NULL,'負債合計');
INSERT INTO `bs_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `name`) VALUES (15,'11',NULL,'投資主資本');
INSERT INTO `bs_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `name`) VALUES (16,'12',NULL,'剰余金');
INSERT INTO `bs_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `name`) VALUES (17,'13',NULL,'投資主合計');
INSERT INTO `bs_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `name`) VALUES (18,'14',NULL,'純資産合計');
INSERT INTO `bs_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `name`) VALUES (19,'15',NULL,'負債純資産合計');
INSERT INTO `bs_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `name`) VALUES (20,'1','2','流動資産計');
INSERT INTO `bs_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `name`) VALUES (21,'5','2','固定資産計');
INSERT INTO `bs_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `name`) VALUES (22,'8','2','流動負債計');
INSERT INTO `bs_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `name`) VALUES (23,'9','2','固定負債計');
INSERT INTO `bs_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `name`) VALUES (24,'9','4','非流動負債合計');
INSERT INTO `bs_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `name`) VALUES (25,'16',NULL,'新株予約権');
INSERT INTO `bs_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `name`) VALUES (27,'7','11','資産の部合計');
INSERT INTO `bs_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `name`) VALUES (28,'10','11','負債の部合計');
INSERT INTO `bs_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `name`) VALUES (29,'14','11','純資産の部合計');
INSERT INTO `pl_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `priority`, `name`) VALUES (1,'1',NULL,NULL,'営業収益');
INSERT INTO `pl_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `priority`, `name`) VALUES (2,'2',NULL,NULL,'営業費用');
INSERT INTO `pl_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `priority`, `name`) VALUES (3,'3','1',NULL,'営業利益');
INSERT INTO `pl_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `priority`, `name`) VALUES (4,'3','2',NULL,'営業利益又は営業損失（△）');
INSERT INTO `pl_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `priority`, `name`) VALUES (5,'4',NULL,NULL,'営業外収益');
INSERT INTO `pl_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `priority`, `name`) VALUES (6,'5',NULL,NULL,'営業外費用');
INSERT INTO `pl_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `priority`, `name`) VALUES (7,'6',NULL,NULL,'経常利益');
INSERT INTO `pl_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `priority`, `name`) VALUES (8,'7',NULL,NULL,'特別損失');
INSERT INTO `pl_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `priority`, `name`) VALUES (9,'8',NULL,NULL,'税引前当期純利益');
INSERT INTO `pl_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `priority`, `name`) VALUES (10,'9',NULL,NULL,'法人税、住民税及び事業税');
INSERT INTO `pl_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `priority`, `name`) VALUES (11,'10',NULL,NULL,'法人税等合計');
INSERT INTO `pl_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `priority`, `name`) VALUES (12,'11','1',2,'当期純利益');
INSERT INTO `pl_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `priority`, `name`) VALUES (13,'12',NULL,NULL,'前期繰越利益');
INSERT INTO `pl_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `priority`, `name`) VALUES (14,'13',NULL,NULL,'当期未処分利益又は当期未処理損失（△）');
INSERT INTO `pl_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `priority`, `name`) VALUES (15,'3','3',NULL,'営業利益又は営業損失(△)');
INSERT INTO `pl_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `priority`, `name`) VALUES (16,'3','4',NULL,'営業損失（△）');
INSERT INTO `pl_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `priority`, `name`) VALUES (17,'3','5',NULL,'営業損失(△)');
INSERT INTO `pl_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `priority`, `name`) VALUES (18,'3','6',NULL,'営業利益（△は損失）');
INSERT INTO `pl_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `priority`, `name`) VALUES (19,'3','7',NULL,'営業利益（△損失）');
INSERT INTO `pl_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `priority`, `name`) VALUES (20,'3','8',NULL,'営業活動に係る利益');
INSERT INTO `pl_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `priority`, `name`) VALUES (21,'3','9',NULL,'営業損失');
INSERT INTO `pl_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `priority`, `name`) VALUES (22,'3','10',NULL,'営業損失(△）');
INSERT INTO `pl_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `priority`, `name`) VALUES (23,'3','11',NULL,'営業利益(△損失)');
INSERT INTO `pl_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `priority`, `name`) VALUES (24,'3','12',NULL,'営業利益又は損失（△）');
INSERT INTO `pl_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `priority`, `name`) VALUES (25,'3','13',NULL,'営業利益(△は損失)');
INSERT INTO `pl_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `priority`, `name`) VALUES (26,'3','14',NULL,'営業損失（△)');
INSERT INTO `pl_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `priority`, `name`) VALUES (27,'3','15',NULL,'営業利益又は営業損失(△）');
INSERT INTO `pl_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `priority`, `name`) VALUES (28,'11','2',2,'当期純利益又は当期純損失（△）');
INSERT INTO `pl_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `priority`, `name`) VALUES (29,'11','3',2,'当期純損失（△）');
INSERT INTO `pl_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `priority`, `name`) VALUES (30,'11','4',2,'当期純利益又は当期純損失(△)');
INSERT INTO `pl_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `priority`, `name`) VALUES (31,'11','5',2,'当期純損失(△)');
INSERT INTO `pl_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `priority`, `name`) VALUES (32,'3','16',NULL,'営業利益又は営業損失');
INSERT INTO `pl_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `priority`, `name`) VALUES (33,'11','6',2,'当期純損失(△）');
INSERT INTO `pl_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `priority`, `name`) VALUES (34,'11','7',1,'親会社株主に帰属する当期純利益');
INSERT INTO `pl_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `priority`, `name`) VALUES (35,'11','8',1,'親会社株主に帰属する当期純損失（△）');
INSERT INTO `pl_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `priority`, `name`) VALUES (36,'11','9',1,'親会社株主に帰属する当期純損失(△)');
INSERT INTO `pl_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `priority`, `name`) VALUES (37,'11','10',1,'親会社株主に帰属する当期純利益又は親会社株主に帰属する当期純損失（△）');
INSERT INTO `pl_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `priority`, `name`) VALUES (38,'11','11',1,'親会社株主に帰属する当期純利益又は親会社株主に帰属する当期純損失(△)');
INSERT INTO `pl_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `priority`, `name`) VALUES (39,'11','12',1,'親会社株主に帰属する四半期純利益');
INSERT INTO `pl_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `priority`, `name`) VALUES (40,'11','13',1,'親会社株主に帰属する四半期純利益又は親会社株主に帰属する四半期純損失（△）');
INSERT INTO `pl_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `priority`, `name`) VALUES (41,'11','14',1,'親会社株主に帰属する四半期純利益金額又は親会社株主に帰属する四半期純損失金額（△）');
INSERT INTO `pl_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `priority`, `name`) VALUES (42,'11','15',1,'親会社株主に帰属する四半期純利益又は親会社株主に帰属する四半期（当期）純損失（△）');
INSERT INTO `pl_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `priority`, `name`) VALUES (43,'11','16',2,'四半期純利益');
INSERT INTO `pl_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `priority`, `name`) VALUES (44,'11','17',2,'四半期純利益又は四半期純損失（△）');
INSERT INTO `pl_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `priority`, `name`) VALUES (45,'11','18',2,'四半期純利益又は四半期純損失(△)');
INSERT INTO `pl_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `priority`, `name`) VALUES (46,'11','19',2,'四半期（当期）純利益');
INSERT INTO `pl_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `priority`, `name`) VALUES (47,'11','20',2,'四半期(当期)純利益');
INSERT INTO `pl_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `priority`, `name`) VALUES (48,'11','21',2,'四半期純利益（△は純損失）');
INSERT INTO `pl_subject` (`id`, `outline_subject_id`, `detail_subject_id`, `priority`, `name`) VALUES (49,'11','22',2,'四半期純利益(△は純損失)');
INSERT INTO `scraping_keyword` (`id`, `financial_statement_id`, `keyword`, `priority`, `remarks`, `created_at`) VALUES (1,'1','jpcrp_cor:ConsolidatedBalanceSheetTextBlock',NULL,'連結貸借対照表','2020-07-11 22:19:59');
INSERT INTO `scraping_keyword` (`id`, `financial_statement_id`, `keyword`, `priority`, `remarks`, `created_at`) VALUES (2,'1','jpcrp_cor:BalanceSheetTextBlock',NULL,'貸借対照表','2020-07-11 22:19:59');
INSERT INTO `scraping_keyword` (`id`, `financial_statement_id`, `keyword`, `priority`, `remarks`, `created_at`) VALUES (3,'2','jpcrp_cor:ConsolidatedStatementOfIncomeTextBlock',NULL,'連結損益計算書','2020-07-11 22:19:59');
INSERT INTO `scraping_keyword` (`id`, `financial_statement_id`, `keyword`, `priority`, `remarks`, `created_at`) VALUES (4,'2','jpcrp_cor:StatementOfIncomeTextBlock',NULL,'損益計算書','2020-07-11 22:19:59');
INSERT INTO `scraping_keyword` (`id`, `financial_statement_id`, `keyword`, `priority`, `remarks`, `created_at`) VALUES (5,'4','jpcrp_cor:IssuedSharesTotalNumberOfSharesEtcTextBlock',NULL,'株式総数','2020-07-11 22:19:59');
INSERT INTO `scraping_keyword` (`id`, `financial_statement_id`, `keyword`, `priority`, `remarks`, `created_at`) VALUES (6,'1','jpcrp_cor:QuarterlyConsolidatedBalanceSheetTextBlock',NULL,'四半期連結貸借対照表','2021-07-09 16:47:14');
INSERT INTO `scraping_keyword` (`id`, `financial_statement_id`, `keyword`, `priority`, `remarks`, `created_at`) VALUES (7,'2','jpcrp_cor:YearToQuarterEndConsolidatedStatementOfComprehensiveIncomeSingleStatementTextBlock',NULL,'四半期連結損益及び包括利益計算書','2021-07-09 16:47:14');
INSERT INTO `scraping_keyword` (`id`, `financial_statement_id`, `keyword`, `priority`, `remarks`, `created_at`) VALUES (8,'2','jpcrp_cor:YearToQuarterEndConsolidatedStatementOfIncomeTextBlock',NULL,'四半期連結損益計算書及び四半期連結包括利益計算書','2021-08-09 12:17:45');
INSERT INTO `scraping_keyword` (`id`, `financial_statement_id`, `keyword`, `priority`, `remarks`, `created_at`) VALUES (9,'1','jpcrp_cor:QuarterlyBalanceSheetTextBlock',NULL,'四半期財務諸表','2021-08-09 19:51:30');
INSERT INTO `scraping_keyword` (`id`, `financial_statement_id`, `keyword`, `priority`, `remarks`, `created_at`) VALUES (10,'2','jpcrp_cor:YearToQuarterEndStatementOfIncomeTextBlock',NULL,'四半期損益計算書','2021-08-09 19:51:30');
INSERT INTO `scraping_keyword` (`id`, `financial_statement_id`, `keyword`, `priority`, `remarks`, `created_at`) VALUES (11,'1','jpigp_cor:CondensedQuarterlyConsolidatedStatementOfFinancialPositionIFRSTextBlock',NULL,'要約四半期連結財務諸表','2021-08-09 19:56:50');
INSERT INTO `scraping_keyword` (`id`, `financial_statement_id`, `keyword`, `priority`, `remarks`, `created_at`) VALUES (12,'2','jpigp_cor:CondensedYearToQuarterEndConsolidatedStatementOfProfitOrLossIFRSTextBlock',NULL,'要約四半期連結損益計算書','2021-08-09 19:56:50');
INSERT INTO `scraping_keyword` (`id`, `financial_statement_id`, `keyword`, `priority`, `remarks`, `created_at`) VALUES (14,'2','jpigp_cor:CondensedYearToQuarterEndConsolidatedStatementOfComprehensiveIncomeSingleStatementIFRSTextBlock',NULL,'要約四半期連結包括利益計算書','2021-09-19 20:26:01');
INSERT INTO `scraping_keyword` (`id`, `financial_statement_id`, `keyword`, `priority`, `remarks`, `created_at`) VALUES (16,'1','jpigp_cor:ConsolidatedStatementOfFinancialPositionIFRSTextBlock',NULL,'連結財政状態計算書','2022-07-31 12:38:44');
INSERT INTO `scraping_keyword` (`id`, `financial_statement_id`, `keyword`, `priority`, `remarks`, `created_at`) VALUES (17,'2','jpigp_cor:ConsolidatedStatementOfProfitOrLossIFRSTextBlock',NULL,'連結損益計算書','2022-07-31 12:39:43');
INSERT INTO `scraping_keyword` (`id`, `financial_statement_id`, `keyword`, `priority`, `remarks`, `created_at`) VALUES (18,'1','jpcrp_cor:SemiAnnualConsolidatedBalanceSheetTextBlock',NULL,'中間連結貸借対照表','2026-07-17 13:29:50');
INSERT INTO `scraping_keyword` (`id`, `financial_statement_id`, `keyword`, `priority`, `remarks`, `created_at`) VALUES (19,'1','jpcrp_cor:SemiAnnualBalanceSheetTextBlock',NULL,'中間貸借対照表','2026-07-17 13:29:50');
INSERT INTO `scraping_keyword` (`id`, `financial_statement_id`, `keyword`, `priority`, `remarks`, `created_at`) VALUES (20,'1','jpcrp_cor:Type1SemiAnnualConsolidatedBalanceSheetTextBlock',NULL,'第一種中間連結貸借対照表','2026-07-17 13:29:50');
INSERT INTO `scraping_keyword` (`id`, `financial_statement_id`, `keyword`, `priority`, `remarks`, `created_at`) VALUES (21,'1','jpcrp_cor:Type1SemiAnnualBalanceSheetTextBlock',NULL,'第一種中間貸借対照表','2026-07-17 13:29:50');
INSERT INTO `scraping_keyword` (`id`, `financial_statement_id`, `keyword`, `priority`, `remarks`, `created_at`) VALUES (22,'1','jpcrp_cor:SemiAnnualConsolidatedBalanceSheetUSGAAPTextBlock',NULL,'中間連結貸借対照表（USGAAP）','2026-07-17 13:29:50');
INSERT INTO `scraping_keyword` (`id`, `financial_statement_id`, `keyword`, `priority`, `remarks`, `created_at`) VALUES (23,'1','jpigp_cor:CondensedSemiAnnualConsolidatedStatementOfFinancialPositionIFRSTextBlock',NULL,'要約中間連結財政状態計算書（IFRS）','2026-07-17 13:29:50');
INSERT INTO `scraping_keyword` (`id`, `financial_statement_id`, `keyword`, `priority`, `remarks`, `created_at`) VALUES (24,'1','jpcrp_cor:CondensedSemiAnnualConsolidatedStatementOfFinancialPositionJMISTextBlock',NULL,'要約中間連結財政状態計算書（JMIS）','2026-07-17 13:29:50');
INSERT INTO `scraping_keyword` (`id`, `financial_statement_id`, `keyword`, `priority`, `remarks`, `created_at`) VALUES (25,'2','jpcrp_cor:SemiAnnualConsolidatedStatementOfIncomeTextBlock',NULL,'中間連結損益計算書','2026-07-17 13:29:50');
INSERT INTO `scraping_keyword` (`id`, `financial_statement_id`, `keyword`, `priority`, `remarks`, `created_at`) VALUES (26,'2','jpcrp_cor:SemiAnnualConsolidatedStatementOfComprehensiveIncomeSingleStatementTextBlock',NULL,'中間連結包括利益計算書','2026-07-17 13:29:50');
INSERT INTO `scraping_keyword` (`id`, `financial_statement_id`, `keyword`, `priority`, `remarks`, `created_at`) VALUES (27,'2','jpcrp_cor:SemiAnnualStatementOfIncomeTextBlock',NULL,'中間損益計算書','2026-07-17 13:29:50');
INSERT INTO `scraping_keyword` (`id`, `financial_statement_id`, `keyword`, `priority`, `remarks`, `created_at`) VALUES (28,'2','jpcrp_cor:Type1SemiAnnualConsolidatedStatementOfIncomeTextBlock',NULL,'第一種中間連結損益計算書','2026-07-17 13:29:50');
INSERT INTO `scraping_keyword` (`id`, `financial_statement_id`, `keyword`, `priority`, `remarks`, `created_at`) VALUES (29,'2','jpcrp_cor:Type1SemiAnnualConsolidatedStatementOfComprehensiveIncomeSingleStatementTextBlock',NULL,'第一種中間連結包括利益計算書','2026-07-17 13:29:50');
INSERT INTO `scraping_keyword` (`id`, `financial_statement_id`, `keyword`, `priority`, `remarks`, `created_at`) VALUES (30,'2','jpcrp_cor:Type1SemiAnnualStatementOfIncomeTextBlock',NULL,'第一種中間損益計算書','2026-07-17 13:29:50');
INSERT INTO `scraping_keyword` (`id`, `financial_statement_id`, `keyword`, `priority`, `remarks`, `created_at`) VALUES (31,'2','jpcrp_cor:SemiAnnualConsolidatedStatementOfIncomeUSGAAPTextBlock',NULL,'中間連結損益計算書（USGAAP）','2026-07-17 13:29:50');
INSERT INTO `scraping_keyword` (`id`, `financial_statement_id`, `keyword`, `priority`, `remarks`, `created_at`) VALUES (32,'2','jpcrp_cor:SemiAnnualConsolidatedStatementOfComprehensiveIncomeSingleStatementUSGAAPTextBlock',NULL,'中間連結包括利益計算書（USGAAP）','2026-07-17 13:29:50');
INSERT INTO `scraping_keyword` (`id`, `financial_statement_id`, `keyword`, `priority`, `remarks`, `created_at`) VALUES (33,'2','jpigp_cor:CondensedSemiAnnualConsolidatedStatementOfProfitOrLossIFRSTextBlock',NULL,'要約中間連結損益計算書（IFRS）','2026-07-17 13:29:50');
INSERT INTO `view_filter_setting` (`id`, `discount_rate`, `outlier_of_standard_deviation`, `coefficient_of_variation`, `diff_forecast_stock`, `corporate_size`) VALUES (1,120.00,10000.00,0.500,100.00,300);
SET FOREIGN_KEY_CHECKS = 1;
