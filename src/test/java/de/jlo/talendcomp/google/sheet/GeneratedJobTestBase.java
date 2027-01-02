package de.jlo.talendcomp.google.sheet;

import java.nio.file.Paths;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;

import org.junit.After;
import org.junit.Before;
import org.talend.core.model.metadata.IMetadataColumn;
import org.talend.core.model.metadata.types.JavaTypesManager;

import de.jlo.talendcomp.javajet.JavaSourceCompiler;
import de.jlo.talendcomp.javajet.JetComponent;
import de.jlo.talendcomp.javajet.mock.FakeConnection;
import de.jlo.talendcomp.javajet.mock.FakeMetadataTable;
import de.jlo.talendcomp.javajet.mock.FakeNode;
import de.jlo.talendcomp.javajet.mock.FakeProcess;

/**
 * Generates the job code from the real javajet templates (mock-talend-javajet), compiles and runs it.
 * The requests go to {@link FakeSheetsTransport} instead of Google.
 * Input job:  tGoogleSheetInput_1 --row1--&gt; tLogRow_1
 * Output job: tFixedFlowInput_1 --row1--&gt; tGoogleSheetOutput_1
 */
public abstract class GeneratedJobTestBase {

	protected FakeSheetsTransport google;
	private static int counter = 0;

	@Before
	public void setUpFake() {
		google = new FakeSheetsTransport();
		GoogleSheet.setTestTransport(google);
	}

	@After
	public void tearDownFake() {
		GoogleSheet.setTestTransport(null);
	}

	private static String struct(String name, FakeMetadataTable schema) {
		StringBuilder sb = new StringBuilder("public static class " + name + "Struct {\n");
		for (IMetadataColumn col : schema.getListColumns()) {
			sb.append("public ").append(JavaTypesManager.getTypeToGenerate(col.getTalendType(), col.isNullable()))
					.append(" ").append(col.getLabel()).append(";\n");
		}
		return sb.append("}\n").toString();
	}

	private static String header(String className, String inputType) {
		return "package jobgen;\nimport java.math.BigDecimal;\nimport java.util.*;\n" // Studio adds these imports too
				+ "@SuppressWarnings(\"unused\")\n"
				+ "public class " + className + " implements java.util.function.BiFunction<" + inputType + ", java.util.Map<String, Object>, java.util.List<Object[]>> {\n"
				+ "private final String jobName = \"test_job\";\n"; // Studio declares it in every job
	}

	/** Creates a node of the component with a schema, the caller sets the parameters */
	protected static FakeNode createNode(String componentName, FakeMetadataTable schema) {
		JetComponent component = JetComponent.load(Paths.get("src/main/components/" + componentName));
		FakeNode node = component.createNode(componentName + "_1");
		node.setSchema(schema.copy(componentName + "_1"));
		return node;
	}

	/**
	 * Compiles a job reading with the node, the result has one Object[] per delivered row with the values of the schema columns
	 */
	@SuppressWarnings("unchecked")
	protected static BiFunction<Object, Map<String, Object>, List<Object[]>> inputJob(FakeNode node, FakeMetadataTable schema) throws Exception {
		JetComponent component = JetComponent.load(Paths.get("src/main/components/tGoogleSheetInput"));
		FakeProcess process = new FakeProcess("read_job");
		process.addNode(node);
		FakeNode target = process.addNode(new FakeNode("tLogRow_1", "tLogRow")).setSchema(schema.copy("tLogRow_1"));
		FakeConnection.connect(node, target, "row1");
		StringBuilder values = new StringBuilder();
		for (IMetadataColumn col : schema.getListColumns()) {
			values.append(values.length() > 0 ? ", " : "").append("row1.").append(col.getLabel());
		}
		String className = "ReadJob" + (++counter);
		String src = header(className, "Object")
				+ struct("row1", schema)
				+ "public java.util.List<Object[]> apply(Object in, java.util.Map<String, Object> globalMap) {\n"
				+ "try { return run(globalMap); } catch (Exception e) { throw new RuntimeException(e.getMessage(), e); }\n}\n"
				+ "private java.util.List<Object[]> run(java.util.Map<String, Object> globalMap) throws Exception {\n"
				+ "java.util.List<Object[]> result = new java.util.ArrayList<>();\n"
				+ "row1Struct row1 = null;\n"
				+ component.generate(JetComponent.BEGIN, node) + "\n"
				+ "result.add(new Object[] {" + values + "});\n"
				+ component.generate(JetComponent.END, node) + "\n"
				+ "return result;\n}\n}\n";
		return (BiFunction<Object, Map<String, Object>, List<Object[]>>) new JavaSourceCompiler()
				.compile("jobgen." + className, src).getDeclaredConstructor().newInstance();
	}

	/**
	 * Compiles a job writing the given rows (one Object[] per row, values in the order of the schema) with the node
	 */
	@SuppressWarnings("unchecked")
	protected static BiFunction<List<Object[]>, Map<String, Object>, List<Object[]>> outputJob(FakeNode node, FakeMetadataTable schema) throws Exception {
		JetComponent component = JetComponent.load(Paths.get("src/main/components/tGoogleSheetOutput"));
		FakeProcess process = new FakeProcess("write_job");
		FakeNode source = process.addNode(new FakeNode("tFixedFlowInput_1", "tFixedFlowInput")).setSchema(schema.copy("tFixedFlowInput_1"));
		process.addNode(node);
		FakeConnection.connect(source, node, "row1");
		StringBuilder assign = new StringBuilder();
		int i = 0;
		for (IMetadataColumn col : schema.getListColumns()) {
			String type = JavaTypesManager.getTypeToGenerate(col.getTalendType(), true);
			assign.append("row1.").append(col.getLabel()).append(" = (").append(type).append(") v[").append(i++).append("];\n");
		}
		String className = "WriteJob" + (++counter);
		String src = header(className, "java.util.List<Object[]>")
				+ struct("row1", schema)
				+ "public java.util.List<Object[]> apply(java.util.List<Object[]> in, java.util.Map<String, Object> globalMap) {\n"
				+ "try { return run(in, globalMap); } catch (Exception e) { throw new RuntimeException(e.getMessage(), e); }\n}\n"
				+ "private java.util.List<Object[]> run(java.util.List<Object[]> in, java.util.Map<String, Object> globalMap) throws Exception {\n"
				+ "row1Struct row1 = new row1Struct();\n"
				+ component.generate(JetComponent.BEGIN, node) + "\n"
				+ "for (Object[] v : in) {\n"
				+ "row1 = new row1Struct();\n"
				+ assign
				+ component.generate(JetComponent.MAIN, node) + "\n"
				+ "}\n"
				+ component.generate(JetComponent.END, node) + "\n"
				+ "return null;\n}\n}\n";
		return (BiFunction<List<Object[]>, Map<String, Object>, List<Object[]>>) new JavaSourceCompiler()
				.compile("jobgen." + className, src).getDeclaredConstructor().newInstance();
	}

	protected static Object[] row(Object... values) {
		return values;
	}

}
