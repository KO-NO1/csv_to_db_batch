package com.udemy.ex.config;

import java.nio.charset.StandardCharsets;

import javax.sql.DataSource;

import org.springframework.batch.core.Job;
import org.springframework.batch.core.Step;
import org.springframework.batch.core.configuration.annotation.StepScope;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.batch.core.launch.support.RunIdIncrementer;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.item.ItemProcessor;
import org.springframework.batch.item.database.BeanPropertyItemSqlParameterSourceProvider;
import org.springframework.batch.item.database.JdbcBatchItemWriter;
import org.springframework.batch.item.file.FlatFileItemReader;
import org.springframework.batch.item.file.mapping.BeanWrapperFieldSetMapper;
import org.springframework.batch.item.file.mapping.DefaultLineMapper;
import org.springframework.batch.item.file.transform.DelimitedLineTokenizer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.transaction.PlatformTransactionManager;

import com.udemy.ex.model.Employee;

@Configuration
public class SpringConfig {
	
    private final JobLauncher jobLauncher;
    private final JobRepository jobRepository;
    private final PlatformTransactionManager transactionManager;
    
    @Autowired
    @Qualifier("EmpItemProcessor")
    private ItemProcessor<Employee,Employee> empItemProcessor;// ItemProcessorのインジェクション
    
    
    @Value("${csv.path}")
    private Resource inputCSV;
    
    @Autowired
    private DataSource dataSource;
    
    // SQL文の定義
    private static final String INSERT_EMPLOYEE = "INSERT INTO EMPLOYEE (empNumber, empName, jobTitle, mgrNumber, hireDate) "//DBのカラム名と一致させる
			+ "VALUES (:empNumber, :empName, :jobTitle, :mgrNumber, :hireDate)"
			+ "ON DUPLICATE KEY UPDATE empName = VALUES(empName), "
			+ "jobTitle = VALUES(jobTitle),"
			+ " mgrNumber = VALUES(mgrNumber), "
			+ "hireDate = VALUES(hireDate);";//Employeeクラスのフィールド名と一致させる
    
	public SpringConfig(JobLauncher jobLauncher, JobRepository jobRepository,
			PlatformTransactionManager transactionManager) {
		super();
		this.jobLauncher = jobLauncher;
		this.jobRepository = jobRepository;
		this.transactionManager = transactionManager;
	}
    
	@Bean
	@StepScope
	
	public FlatFileItemReader<Employee> employeeItemReader() { // @Autowired FlatFileItemReader<Employee> employeeItemReaderで取得可能
	    FlatFileItemReader<Employee> reader = new FlatFileItemReader<>();
	    reader.setResource(inputCSV);
	    reader.setLinesToSkip(1); // ヘッダー行をスキップ
	    reader.setEncoding(StandardCharsets.UTF_8.name());// 文字エンコーディングをUTF-8に設定
	    
	    BeanWrapperFieldSetMapper<Employee> fieldSetMapper = new BeanWrapperFieldSetMapper<>();// フィールドセットマッパーの作成
	    fieldSetMapper.setTargetType(Employee.class);// Employeeクラスにマッピング
	    
	    DelimitedLineTokenizer lineTokenizer = new DelimitedLineTokenizer();// 区切り文字トークナイザーの作成
	    String[] csvTitleArray = new String[] {"empNumber", "empName", "jobTitle", "mgrNumber", "hireDate"};// CSVのタイトル行に対応するフィード名の配列 カラム名と一致させる
	    lineTokenizer.setNames(csvTitleArray);// フィールド名を設定
	    
	    DefaultLineMapper<Employee> lineMapper = new DefaultLineMapper<>(); // ラインマッパーの作成
	    lineMapper.setFieldSetMapper(fieldSetMapper);// フィールドセットマッパーを設定
	    lineMapper.setLineTokenizer(lineTokenizer);// トークナイザーを設定
	    reader.setLineMapper(lineMapper);// ラインマッパーをリーダーに設定

	    return reader;
	}
	
	@Bean
	@StepScope // ステップごとにいんスタンスを生成	
	public JdbcBatchItemWriter<Employee> jdbcBatchItemWriter() { // @Autowired JdbcBatchItemWriter<Employee> jdbcBatchItemWriterで取得可能
	    JdbcBatchItemWriter<Employee> writer = new JdbcBatchItemWriter<>();//バインド変数対応のJDBCバッチライターを作成
	    writer.setDataSource(dataSource);// データソースを設定
	    writer.setSql(INSERT_EMPLOYEE);// SQL文を設定
	    writer.setItemSqlParameterSourceProvider(new BeanPropertyItemSqlParameterSourceProvider<Employee>());// sqlのバインド変数（:empNumber）に自動でマッピングするして代入するプロバイダーを設定
	    return writer;
	}
	
	@Bean
	public Step chunkStep() {
	    return new StepBuilder("chunkyStep", jobRepository)
	            .<Employee, Employee>chunk(1, transactionManager) // プロセッサーの入出力型とチャンクサイズを設定 １件ずつ処理
	            .reader(employeeItemReader()) // リーダーを設定
	            .processor(empItemProcessor) // プロセッサーを設定
	            .writer(jdbcBatchItemWriter()) // ライターを設定
	            .build();
	
	}
	
	@Bean
	public Job chunkJob() {
	    return new JobBuilder("chunkJob", jobRepository)
	    		.incrementer(new RunIdIncrementer()) // ジョブインクリメンターを設定　あるとジョブの再実行が可能
	            .start(chunkStep()) // ステップを設定
	            .build();
	}
	
}
