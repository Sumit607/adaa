rm -rf /tmp/t; mkdir /tmp/t; J=src/com/sumit/galla; javac -encoding UTF-8 -d /tmp/t $J/{Parser,Ledger,Words,Rules}.java test/T.java 2>&1 | grep -A3 error; java -cp /tmp/t T 2>/dev/null
